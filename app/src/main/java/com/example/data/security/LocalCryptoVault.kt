package com.example.data.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface VaultKeyProvider {
    fun getOrCreateKey(): SecretKey
}

class AndroidKeyStoreKeyProvider(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : VaultKeyProvider {

    override fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()

        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "localnode_vault_aes256_v1"
    }
}

/**
 * Encrypts sensitive local database fields (API keys, named system prompts,
 * per-model prompt overrides, and session prompts) using Android Keystore
 * AES-256-GCM authenticated encryption with a fresh random IV per write.
 */
class LocalCryptoVault(
    private val keyProvider: VaultKeyProvider = AndroidKeyStoreKeyProvider()
) {
    fun isEncrypted(value: String): Boolean = value.startsWith(PREFIX)

    fun encrypt(plaintext: String): String {
        if (plaintext.isEmpty() || isEncrypted(plaintext)) return plaintext
        return try {
            val key = keyProvider.getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val ctB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
            "$PREFIX$ivB64:$ctB64"
        } catch (e: Exception) {
            Log.e(TAG, "Failed to encrypt sensitive value (${e.javaClass.simpleName})")
            throw IllegalStateException("Unable to encrypt sensitive local data.", e)
        }
    }

    fun encryptNullable(plaintext: String?): String? {
        if (plaintext == null) return null
        return encrypt(plaintext)
    }

    fun decrypt(stored: String): String {
        if (stored.isEmpty() || !isEncrypted(stored)) return stored
        return try {
            val payload = stored.removePrefix(PREFIX)
            val separatorIdx = payload.indexOf(':')
            if (separatorIdx <= 0 || separatorIdx >= payload.lastIndex) {
                return ""
            }
            val iv = Base64.decode(payload.substring(0, separatorIdx), Base64.NO_WRAP)
            val cipherBytes = Base64.decode(payload.substring(separatorIdx + 1), Base64.NO_WRAP)
            val key = keyProvider.getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to decrypt stored value (${e.javaClass.simpleName})")
            ""
        }
    }

    fun decryptNullable(stored: String?): String? {
        if (stored == null) return null
        return decrypt(stored)
    }

    companion object {
        private const val TAG = "LocalCryptoVault"
        private const val PREFIX = "enc:v1:"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128

        @Volatile
        private var INSTANCE: LocalCryptoVault? = null

        fun getInstance(): LocalCryptoVault {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: LocalCryptoVault().also { INSTANCE = it }
            }
        }
    }
}
