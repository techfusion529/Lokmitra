package com.techfusion.lokmitra.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import com.techfusion.lokmitra.core.network.ApiConfig
import com.techfusion.lokmitra.domain.model.DigiLockerConnectionState
import com.techfusion.lokmitra.domain.model.DigiLockerConnectionStatus
import com.techfusion.lokmitra.domain.model.DigiLockerDocument
import com.techfusion.lokmitra.domain.model.DigiLockerMode
import com.techfusion.lokmitra.domain.model.DigiLockerRuntimeConfig
import com.techfusion.lokmitra.domain.model.DigiLockerVerifiedProfile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

data class PendingDigiLockerPkce(
    val codeVerifier: String,
    val state: String,
    val createdAtEpochMs: Long
)

interface DigiLockerSessionStore {
    val runtimeConfigFlow: Flow<DigiLockerRuntimeConfig>

    fun getRuntimeConfig(): DigiLockerRuntimeConfig
    fun saveRuntimeConfig(backendBaseUrl: String, clientId: String, authBaseUrl: String)

    fun savePendingPkce(pending: PendingDigiLockerPkce)
    fun getPendingPkce(): PendingDigiLockerPkce?
    fun clearPendingPkce()

    fun saveSession(
        accessToken: String,
        expiresAtEpochMs: Long,
        connectionState: DigiLockerConnectionState
    )

    fun getAccessToken(): String?
    fun getConnectionState(): DigiLockerConnectionState
    fun clearSession()
    fun clearAll()
}

@Serializable
private data class StoredDigiLockerSnapshot(
    val status: String,
    val mode: String,
    val connectedAtLabel: String? = null,
    val tokenExpiresAtEpochMs: Long? = null,
    val fullName: String? = null,
    val state: String? = null,
    val district: String? = null,
    val yearOfBirth: String? = null,
    val maskedReference: String? = null,
    val issuedDocuments: List<StoredDigiLockerDoc> = emptyList()
)

@Serializable
private data class StoredDigiLockerDoc(
    val uri: String,
    val docType: String,
    val name: String,
    val issuer: String,
    val issueDate: String,
    val verified: Boolean = true,
    val mimeType: String = "application/pdf"
)

/**
 * Encrypts DigiLocker OAuth tokens, PKCE verifiers, optional runtime Client IDs, and
 * fetched issued-document metadata using Android Keystore AES-256-GCM.
 */
@Singleton
class KeystoreDigiLockerSessionStore @Inject constructor(
    @ApplicationContext context: Context,
    private val json: Json,
    private val apiConfig: ApiConfig
) : DigiLockerSessionStore {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _runtimeConfigFlow = MutableStateFlow(readRuntimeConfig())
    override val runtimeConfigFlow: Flow<DigiLockerRuntimeConfig> = _runtimeConfigFlow.asStateFlow()

    override fun getRuntimeConfig(): DigiLockerRuntimeConfig = _runtimeConfigFlow.value

    override fun saveRuntimeConfig(
        backendBaseUrl: String,
        clientId: String,
        authBaseUrl: String
    ) {
        prefs.edit {
            val cleanBackend = backendBaseUrl.trim()
            if (cleanBackend.isNotEmpty()) {
                putString(KEY_RUNTIME_BACKEND_URL, cleanBackend)
            } else {
                remove(KEY_RUNTIME_BACKEND_URL)
            }

            val cleanClient = clientId.trim()
            if (cleanClient.isNotEmpty()) {
                putString(KEY_RUNTIME_CLIENT_ID_ENC, encrypt(cleanClient))
            } else {
                remove(KEY_RUNTIME_CLIENT_ID_ENC)
            }

            val cleanAuth = authBaseUrl.trim().ifEmpty { "https://digilocker.meripehchaan.gov.in/" }
            putString(KEY_RUNTIME_AUTH_URL, cleanAuth)
        }
        _runtimeConfigFlow.value = readRuntimeConfig()
    }

    override fun savePendingPkce(pending: PendingDigiLockerPkce) {
        prefs.edit {
            putString(KEY_PKCE_VERIFIER_ENC, encrypt(pending.codeVerifier))
            putString(KEY_PKCE_STATE, pending.state)
            putLong(KEY_PKCE_CREATED_AT, pending.createdAtEpochMs)
        }
    }

    override fun getPendingPkce(): PendingDigiLockerPkce? {
        val encVerifier = prefs.getString(KEY_PKCE_VERIFIER_ENC, null) ?: return null
        val state = prefs.getString(KEY_PKCE_STATE, null) ?: return null
        val createdAt = prefs.getLong(KEY_PKCE_CREATED_AT, 0L)
        val verifier = runCatching { decrypt(encVerifier) }.getOrNull() ?: return null
        return PendingDigiLockerPkce(
            codeVerifier = verifier,
            state = state,
            createdAtEpochMs = createdAt
        )
    }

    override fun clearPendingPkce() {
        prefs.edit {
            remove(KEY_PKCE_VERIFIER_ENC)
            remove(KEY_PKCE_STATE)
            remove(KEY_PKCE_CREATED_AT)
        }
    }

    override fun saveSession(
        accessToken: String,
        expiresAtEpochMs: Long,
        connectionState: DigiLockerConnectionState
    ) {
        val snapshot = StoredDigiLockerSnapshot(
            status = connectionState.status.name,
            mode = connectionState.mode.name,
            connectedAtLabel = connectionState.connectedAtLabel,
            tokenExpiresAtEpochMs = expiresAtEpochMs,
            fullName = connectionState.verifiedProfile?.fullName,
            state = connectionState.verifiedProfile?.state,
            district = connectionState.verifiedProfile?.district,
            yearOfBirth = connectionState.verifiedProfile?.yearOfBirth,
            maskedReference = connectionState.verifiedProfile?.maskedReference,
            issuedDocuments = connectionState.issuedDocuments.map { doc ->
                StoredDigiLockerDoc(
                    uri = doc.uri,
                    docType = doc.docType,
                    name = doc.name,
                    issuer = doc.issuer,
                    issueDate = doc.issueDate,
                    verified = doc.verified,
                    mimeType = doc.mimeType
                )
            }
        )
        val encodedSnapshot = json.encodeToString(snapshot)
        prefs.edit {
            putString(KEY_DL_TOKEN_ENC, encrypt(accessToken))
            putLong(KEY_DL_EXPIRES_AT, expiresAtEpochMs)
            putString(KEY_DL_SNAPSHOT_ENC, encrypt(encodedSnapshot))
        }
    }

    override fun getAccessToken(): String? {
        val encrypted = prefs.getString(KEY_DL_TOKEN_ENC, null) ?: return null
        val expiresAt = prefs.getLong(KEY_DL_EXPIRES_AT, 0L)
        if (expiresAt <= System.currentTimeMillis()) return null
        return runCatching { decrypt(encrypted) }.getOrNull()
    }

    override fun getConnectionState(): DigiLockerConnectionState {
        val encrypted = prefs.getString(KEY_DL_SNAPSHOT_ENC, null)
            ?: return DigiLockerConnectionState()
        val decodedJson = runCatching { decrypt(encrypted) }.getOrNull()
            ?: return DigiLockerConnectionState()
        val snapshot = runCatching {
            json.decodeFromString<StoredDigiLockerSnapshot>(decodedJson)
        }.getOrNull() ?: return DigiLockerConnectionState()

        val status = DigiLockerConnectionStatus.entries.firstOrNull {
            it.name == snapshot.status
        } ?: DigiLockerConnectionStatus.NOT_CONNECTED
        val mode = DigiLockerMode.entries.firstOrNull {
            it.name == snapshot.mode
        } ?: DigiLockerMode.BACKEND_SIMULATED

        val verifiedProfile = if (!snapshot.fullName.isNullOrBlank() &&
            !snapshot.state.isNullOrBlank() &&
            !snapshot.district.isNullOrBlank()
        ) {
            DigiLockerVerifiedProfile(
                fullName = snapshot.fullName,
                state = snapshot.state,
                district = snapshot.district,
                yearOfBirth = snapshot.yearOfBirth,
                maskedReference = snapshot.maskedReference
            )
        } else {
            null
        }

        return DigiLockerConnectionState(
            status = status,
            mode = mode,
            connectedAtLabel = snapshot.connectedAtLabel,
            tokenExpiresAtEpochMs = snapshot.tokenExpiresAtEpochMs,
            verifiedProfile = verifiedProfile,
            issuedDocuments = snapshot.issuedDocuments.map { doc ->
                DigiLockerDocument(
                    uri = doc.uri,
                    docType = doc.docType,
                    name = doc.name,
                    issuer = doc.issuer,
                    issueDate = doc.issueDate,
                    verified = doc.verified,
                    mimeType = doc.mimeType
                )
            }
        )
    }

    override fun clearSession() {
        prefs.edit {
            remove(KEY_PKCE_VERIFIER_ENC)
            remove(KEY_PKCE_STATE)
            remove(KEY_PKCE_CREATED_AT)
            remove(KEY_DL_TOKEN_ENC)
            remove(KEY_DL_EXPIRES_AT)
            remove(KEY_DL_SNAPSHOT_ENC)
        }
    }

    override fun clearAll() {
        prefs.edit { clear() }
        _runtimeConfigFlow.value = readRuntimeConfig()
    }

    private fun readRuntimeConfig(): DigiLockerRuntimeConfig {
        val backendUrl = prefs.getString(KEY_RUNTIME_BACKEND_URL, null)
            ?.takeIf { it.isNotBlank() }
            ?: if (!apiConfig.useMockBackend) apiConfig.baseUrl else ""

        val encClient = prefs.getString(KEY_RUNTIME_CLIENT_ID_ENC, null)
        val clientId = encClient?.let { runCatching { decrypt(it) }.getOrNull() }
            ?.takeIf { it.isNotBlank() }
            .orEmpty()

        val authBaseUrl = prefs.getString(KEY_RUNTIME_AUTH_URL, null)
            ?.takeIf { it.isNotBlank() }
            ?: "https://digilocker.meripehchaan.gov.in/"

        return DigiLockerRuntimeConfig(
            backendBaseUrl = backendUrl,
            clientId = clientId,
            authBaseUrl = authBaseUrl
        )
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
        const val KEY_ALIAS = "lokmitra_digilocker_session_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
        const val PREFS_NAME = "lokmitra_digilocker_secure_store"
        const val KEY_RUNTIME_BACKEND_URL = "dl_runtime_backend_url"
        const val KEY_RUNTIME_CLIENT_ID_ENC = "dl_runtime_client_id_enc"
        const val KEY_RUNTIME_AUTH_URL = "dl_runtime_auth_url"
        const val KEY_PKCE_VERIFIER_ENC = "dl_pkce_verifier_enc"
        const val KEY_PKCE_STATE = "dl_pkce_state"
        const val KEY_PKCE_CREATED_AT = "dl_pkce_created_at"
        const val KEY_DL_TOKEN_ENC = "dl_token_enc"
        const val KEY_DL_EXPIRES_AT = "dl_expires_at"
        const val KEY_DL_SNAPSHOT_ENC = "dl_snapshot_enc"
    }
}
