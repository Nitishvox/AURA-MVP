package com.aura.core.security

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
 * Stores the short-lived access token encrypted with an Android Keystore AES-GCM key.
 * The plaintext token never goes into SharedPreferences. Email and expiry are kept alongside.
 */
class TokenStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("aura_secure", Context.MODE_PRIVATE)

    private fun keyStore(): KeyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun getOrCreateKey(): SecretKey {
        val store = keyStore()
        (store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private fun encrypt(plaintext: String): String? = try {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = cipher.iv + ciphertext
        Base64.encodeToString(combined, Base64.NO_WRAP)
    } catch (_: Exception) {
        null
    }

    private fun decrypt(encoded: String): String? = try {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        if (combined.size <= IV_BYTES) null else {
            val iv = combined.copyOfRange(0, IV_BYTES)
            val ciphertext = combined.copyOfRange(IV_BYTES, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }
    } catch (_: Exception) {
        null
    }

    fun saveSession(token: String, email: String, name: String, expiresAtMillis: Long) {
        val encrypted = encrypt(token)
        prefs.edit()
            .putString(KEY_TOKEN, encrypted)
            .putString(KEY_EMAIL, email)
            .putString(KEY_NAME, name)
            .putLong(KEY_EXPIRES, expiresAtMillis)
            .apply()
    }

    fun getToken(): String? {
        val expires = prefs.getLong(KEY_EXPIRES, 0L)
        if (expires in 1 until System.currentTimeMillis()) {
            prefs.edit().remove(KEY_TOKEN).apply()
            return null
        }
        val encrypted = prefs.getString(KEY_TOKEN, null) ?: return null
        return decrypt(encrypted)
    }

    fun getEmail(): String? = prefs.getString(KEY_EMAIL, null)

    fun getName(): String? = prefs.getString(KEY_NAME, null)

    fun isSignedIn(): Boolean = getToken() != null

    /** Saves the server access key encrypted with the Keystore. It is never shown again. */
    fun saveServerKey(key: String) {
        val encrypted = encrypt(key.trim())
        prefs.edit().putString(KEY_SERVER, encrypted).apply()
    }

    fun getServerKey(): String? {
        val encrypted = prefs.getString(KEY_SERVER, null) ?: return null
        return decrypt(encrypted)?.takeIf { it.isNotBlank() }
    }

    fun hasServerKey(): Boolean = getServerKey() != null

    fun clearServerKey() {
        prefs.edit().remove(KEY_SERVER).apply()
    }

    /** Clears the sign-in session only. The saved server access key stays on this device. */
    fun clear() {
        prefs.edit().remove(KEY_TOKEN).remove(KEY_EMAIL).remove(KEY_NAME).remove(KEY_EXPIRES).apply()
    }

    companion object {
        private const val ALIAS = "aura_access_token_key"
        private const val IV_BYTES = 12
        private const val KEY_TOKEN = "token"
        private const val KEY_EMAIL = "email"
        private const val KEY_NAME = "name"
        private const val KEY_EXPIRES = "expires_at"
        private const val KEY_SERVER = "server_access_key"
    }
}
