package com.nexa.browser

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts a user-supplied AI provider key at rest with an Android Keystore AES-GCM key.
 * This protects local storage; it does not make a shared key embedded in an APK secret.
 */
internal object ApiKeyVault {
    private const val PREFS = "nexa_ai"
    private const val ENCRYPTED_KEY = "api_key_encrypted_v1"
    private const val LEGACY_KEY = "api_key"
    private const val ALIAS = "nexa_ai_provider_key_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    fun read(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getString(ENCRYPTED_KEY, null)
        if (!stored.isNullOrBlank()) {
            return runCatching { decrypt(stored) }.getOrElse {
                prefs.edit().remove(ENCRYPTED_KEY).apply()
                ""
            }
        }

        // Migrate older plaintext preference once, then remove the clear-text value.
        val legacy = prefs.getString(LEGACY_KEY, "").orEmpty()
        if (legacy.isNotBlank()) {
            val migrated = runCatching { save(context, legacy) }.isSuccess
            if (migrated) prefs.edit().remove(LEGACY_KEY).apply()
            return legacy
        }
        return ""
    }

    fun save(context: Context, value: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (value.isBlank()) {
            prefs.edit().remove(ENCRYPTED_KEY).remove(LEGACY_KEY).apply()
            return
        }
        val encrypted = encrypt(value.trim())
        prefs.edit().putString(ENCRYPTED_KEY, encrypted).remove(LEGACY_KEY).apply()
    }

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val bytes = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        return "$iv:$bytes"
    }

    private fun decrypt(payload: String): String {
        val parts = payload.split(':', limit = 2)
        require(parts.size == 2) { "La clave guardada no tiene un formato válido." }
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val cipherText = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(cipherText).toString(Charsets.UTF_8)
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(ALIAS, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }
}
