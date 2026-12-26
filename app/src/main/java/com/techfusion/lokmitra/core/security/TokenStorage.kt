package com.techfusion.lokmitra.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

data class AuthSessionToken(
    val accessToken: String,
    val expiresAtEpochMillis: Long
) {
    fun isExpired(nowEpochMillis: Long = System.currentTimeMillis()): Boolean =
        nowEpochMillis >= expiresAtEpochMillis
}

interface TokenStorage {
    fun saveToken(token: AuthSessionToken)
    fun getToken(): AuthSessionToken?
    fun hasValidSession(nowEpochMillis: Long = System.currentTimeMillis()): Boolean
    fun clear()
}

/**
 * Encrypts short-lived access tokens using an AES-256-GCM key held inside the Android Keystore.
 * Never logs token payloads and never stores OTPs or government portal credentials.
 */
@Singleton
class KeystoreTokenStorage @Inject constructor(
    @ApplicationContext context: Context
) : TokenStorage {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun saveToken(token: AuthSessionToken) {
        val encrypted = encrypt(token.accessToken)
        prefs.edit()
            .putString(KEY_ACCESS_TOKEN_ENC, encrypted)
            .putLong(KEY_EXPIRES_AT, token.expiresAtEpochMillis)
            .apply()
    }

    override fun getToken(): AuthSessionToken? {
        val encrypted = prefs.getString(KEY_ACCESS_TOKEN_ENC, null) ?: return null
        val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L)
        if (expiresAt <= 0L) return null
        val decrypted = runCatching { decrypt(encrypted) }.getOrNull() ?: return null
        return AuthSessionToken(
            accessToken = decrypted,
            expiresAtEpochMillis = expiresAt
        )
    }

    override fun hasValidSession(nowEpochMillis: Long): Boolean {
        val token = getToken() ?: return false
        return token.accessToken.isNotBlank() && !token.isExpired(nowEpochMillis)
    }

    override fun clear() {
        prefs.edit().clear().apply()
    }

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val cipherText = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + cipherText.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(cipherText, 0, combined, 1 + iv.size, cipherText.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        val ivLength = combined[0].toInt() and 0xFF
        val iv = combined.copyOfRange(1, 1 + ivLength)
        val cipherText = combined.copyOfRange(1 + ivLength, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(cipherText), Charsets.UTF_8)
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existingKey = (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
        if (existingKey != null) return existingKey

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "lokmitra_session_token_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
        const val PREFS_NAME = "lokmitra_secure_session"
        const val KEY_ACCESS_TOKEN_ENC = "access_token_enc"
        const val KEY_EXPIRES_AT = "expires_at_epoch_ms"
    }
}
