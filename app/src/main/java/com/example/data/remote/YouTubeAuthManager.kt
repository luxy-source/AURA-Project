package com.example.data.remote

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.models.YouTubeClient
import com.metrolist.innertubex.models.response.AccountMenuResponse
import com.metrolist.innertubex.models.response.AccountsListResponse
import io.ktor.client.call.body
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@Serializable
private data class PersistedYouTubeSession(
    val cookie: String,
    val visitorData: String? = null,
    val dataSyncId: String? = null,
    val authUser: String = "0",
    val delegatedSessionId: String? = null,
    val accountName: String? = null,
    val accountHandle: String? = null,
    val avatarUrl: String? = null,
    val updatedAtMs: Long = 0L,
)

data class YouTubeAccountUiState(
    val isSignedIn: Boolean = false,
    val isVerifying: Boolean = false,
    val displayName: String? = null,
    val channelHandle: String? = null,
    val avatarUrl: String? = null,
    val hasSapCookieAuth: Boolean = false,
    val hasDataSyncId: Boolean = false,
    val errorMessage: String? = null,
)

/**
 * Encrypts the user's YouTube session cookies at rest using Android Keystore (AES-256-GCM)
 * so raw cookies or SAPISID credentials are never written in plaintext to SharedPreferences or DataStore.
 */
private class EncryptedYouTubeSessionStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun save(session: PersistedYouTubeSession): Boolean = runCatching {
        val plaintext = json.encodeToString(session).toByteArray(StandardCharsets.UTF_8)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plaintext)
        val payload = ByteArray(1 + iv.size + encrypted.size)
        payload[0] = iv.size.toByte()
        System.arraycopy(iv, 0, payload, 1, iv.size)
        System.arraycopy(encrypted, 0, payload, 1 + iv.size, encrypted.size)
        val encoded = Base64.encodeToString(payload, Base64.NO_WRAP)
        prefs.edit().putString(KEY_ENCRYPTED_SESSION, encoded).apply()
        true
    }.getOrElse { err ->
        Log.w(TAG, "Failed to encrypt YouTube session: ${InnerTubeLogSanitizer.sanitize(err.message)}")
        false
    }

    fun load(): PersistedYouTubeSession? = runCatching {
        val encoded = prefs.getString(KEY_ENCRYPTED_SESSION, null) ?: return null
        val payload = Base64.decode(encoded, Base64.NO_WRAP)
        if (payload.size < 2) return null
        val ivLen = payload[0].toInt() and 0xFF
        if (ivLen <= 0 || payload.size <= 1 + ivLen) return null
        val iv = payload.copyOfRange(1, 1 + ivLen)
        val ciphertext = payload.copyOfRange(1 + ivLen, payload.size)
        val key = getExistingSecretKey() ?: return null
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        val plaintext = cipher.doFinal(ciphertext).toString(StandardCharsets.UTF_8)
        json.decodeFromString<PersistedYouTubeSession>(plaintext)
    }.getOrElse {
        clear()
        null
    }

    fun clear() {
        prefs.edit().remove(KEY_ENCRYPTED_SESSION).apply()
    }

    private fun getExistingSecretKey(): SecretKey? {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return ks.getKey(KEY_ALIAS, null) as? SecretKey
    }

    private fun getOrCreateSecretKey(): SecretKey {
        getExistingSecretKey()?.let { return it }
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        private const val TAG = "EncryptedYtSessionStore"
        private const val PREFS_NAME = "aura_secure_yt_session"
        private const val KEY_ENCRYPTED_SESSION = "session_gcm_v1"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "aura_yt_session_aes256"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}

/**
 * Manages optional, user-initiated YouTube Music authentication using InnerTubeX v0.14.0's
 * documented `InnerTube.replaceSession(...)`, `hasSapCookieAuth()`, `accountsList()`, and
 * `accountMenu()` APIs. Never hardcodes credentials, never logs cookies/SAPISID/emails, and
 * clears cached anonymous streams whenever auth state changes.
 */
class YouTubeAuthManager(
    context: Context,
    private val clientProvider: InnerTubeXClientProvider,
    private val onSessionChanged: () -> Unit = {},
) {
    private val store = EncryptedYouTubeSessionStore(context.applicationContext)
    private val _accountState = MutableStateFlow(YouTubeAccountUiState())
    val accountState: StateFlow<YouTubeAccountUiState> = _accountState.asStateFlow()

    suspend fun restoreSavedSession() = withContext(Dispatchers.IO) {
        val saved = store.load() ?: return@withContext
        val cleanCookie = sanitizeAndMergeCookies(saved.cookie)
        if (cleanCookie.isBlank()) {
            clearToAnonymous(clearSavedStore = true)
            return@withContext
        }
        val innerTube = clientProvider.innerTube
        innerTube.replaceSession(
            cookie = cleanCookie,
            visitorData = saved.visitorData ?: innerTube.visitorData,
            dataSyncId = saved.dataSyncId,
            authUser = saved.authUser.ifBlank { "0" },
            useLoginForBrowse = true,
            delegatedSessionId = saved.delegatedSessionId,
        )
        val hasSap = runCatching { innerTube.hasSapCookieAuth() }.getOrDefault(false)
        if (!hasSap) {
            clearToAnonymous(clearSavedStore = true)
            return@withContext
        }
        _accountState.value = YouTubeAccountUiState(
            isSignedIn = true,
            displayName = saved.accountName ?: "YouTube Music Account",
            channelHandle = saved.accountHandle,
            avatarUrl = saved.avatarUrl,
            hasSapCookieAuth = true,
            hasDataSyncId = !saved.dataSyncId.isNullOrBlank(),
        )
        clientProvider.recordDiagnosticEvent(
            level = "INFO",
            tag = "YouTubeAuth",
            message = "Restored encrypted YouTube session (hasSapCookieAuth=true, hasDataSyncId=${!saved.dataSyncId.isNullOrBlank()}).",
        )
        refreshAccountMetadataQuietly()
    }

    suspend fun signInWithCookies(cookieHeader: String): Result<YouTubeAccountUiState> = withContext(Dispatchers.IO) {
        val normalizedCookie = sanitizeAndMergeCookies(cookieHeader)
        if (normalizedCookie.isBlank()) {
            val msg = "No YouTube session cookies were detected yet. Finish signing in on music.youtube.com first."
            _accountState.value = _accountState.value.copy(isVerifying = false, errorMessage = msg)
            return@withContext Result.failure(IllegalArgumentException(msg))
        }

        _accountState.value = _accountState.value.copy(isVerifying = true, errorMessage = null)
        val innerTube = clientProvider.innerTube
        val prevSnapshot = innerTube.sessionSnapshot()

        innerTube.replaceSession(
            cookie = normalizedCookie,
            visitorData = prevSnapshot.visitorData,
            dataSyncId = null,
            authUser = "0",
            useLoginForBrowse = true,
            delegatedSessionId = null,
        )

        val hasSap = runCatching { innerTube.hasSapCookieAuth() }.getOrDefault(false)
        if (!hasSap) {
            // Restore prior session cleanly if SAPISID cookie is absent
            innerTube.replaceSession(
                cookie = prevSnapshot.cookie,
                visitorData = prevSnapshot.visitorData,
                dataSyncId = prevSnapshot.dataSyncId,
                authUser = prevSnapshot.authUser,
                useLoginForBrowse = prevSnapshot.useLoginForBrowse,
                delegatedSessionId = prevSnapshot.delegatedSessionId,
            )
            val msg = "YouTube authentication cookie (SAPISID) was not found. Please finish Google sign-in."
            _accountState.value = _accountState.value.copy(isVerifying = false, errorMessage = msg)
            clientProvider.recordDiagnosticEvent("WARN", "YouTubeAuth", "WebView sign-in incomplete: SAPISID cookie missing.")
            return@withContext Result.failure(IllegalStateException(msg))
        }

        var accountName: String? = null
        var channelHandle: String? = null
        var avatarUrl: String? = null
        var dataSyncId: String? = null
        var delegatedId: String? = null

        runCatching {
            val accountsResp = innerTube.accountsList(YouTubeClient.WEB_REMIX).body<AccountsListResponse>()
            val accounts = accountsResp.extractAccounts()
            val selected = accounts.firstOrNull { it.isSelected } ?: accounts.firstOrNull()
            if (selected != null) {
                accountName = selected.name.takeIf { it.isNotBlank() }
                    ?: selected.displayName.takeIf { it.isNotBlank() }
                channelHandle = selected.channelHandle
                avatarUrl = selected.thumbnailUrl
                dataSyncId = selected.dataSyncId
                delegatedId = selected.pageId
            }
        }

        if (accountName.isNullOrBlank() || channelHandle.isNullOrBlank()) {
            runCatching {
                val menuResp = innerTube.accountMenu(YouTubeClient.WEB_REMIX).body<AccountMenuResponse>()
                val info = menuResp.actions.firstNotNullOfOrNull { action ->
                    action.openPopupAction?.popup?.multiPageMenuRenderer?.header?.activeAccountHeaderRenderer?.toAccountInfo()
                }
                if (info != null) {
                    if (accountName.isNullOrBlank()) accountName = info.name
                    if (channelHandle.isNullOrBlank()) channelHandle = info.channelHandle
                    if (avatarUrl.isNullOrBlank()) avatarUrl = info.thumbnailUrl
                }
            }
        }

        val currentVisitor = innerTube.sessionSnapshot().visitorData
        innerTube.replaceSession(
            cookie = normalizedCookie,
            visitorData = currentVisitor,
            dataSyncId = dataSyncId,
            authUser = "0",
            useLoginForBrowse = true,
            delegatedSessionId = delegatedId,
        )

        val persisted = PersistedYouTubeSession(
            cookie = normalizedCookie,
            visitorData = currentVisitor,
            dataSyncId = dataSyncId,
            authUser = "0",
            delegatedSessionId = delegatedId,
            accountName = accountName,
            accountHandle = channelHandle,
            avatarUrl = avatarUrl,
            updatedAtMs = System.currentTimeMillis(),
        )
        val stored = store.save(persisted)

        val uiState = YouTubeAccountUiState(
            isSignedIn = true,
            isVerifying = false,
            displayName = accountName ?: "YouTube Music Account",
            channelHandle = channelHandle,
            avatarUrl = avatarUrl,
            hasSapCookieAuth = true,
            hasDataSyncId = !dataSyncId.isNullOrBlank(),
            errorMessage = if (!stored) "Signed in for this session (encrypted storage unavailable)." else null,
        )
        _accountState.value = uiState
        onSessionChanged()

        clientProvider.recordDiagnosticEvent(
            level = "INFO",
            tag = "YouTubeAuth",
            message = "YouTube Music sign-in verified (hasSapCookieAuth=true, hasDataSyncId=${!dataSyncId.isNullOrBlank()}, persisted=$stored).",
        )
        Result.success(uiState)
    }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        clearToAnonymous(clearSavedStore = true)
        onSessionChanged()
        clientProvider.recordDiagnosticEvent(
            level = "INFO",
            tag = "YouTubeAuth",
            message = "Signed out; InnerTube session reset to ANONYMOUS.",
        )
    }

    private suspend fun refreshAccountMetadataQuietly() {
        val innerTube = clientProvider.innerTube
        runCatching {
            val menuResp = innerTube.accountMenu(YouTubeClient.WEB_REMIX).body<AccountMenuResponse>()
            val info = menuResp.actions.firstNotNullOfOrNull { action ->
                action.openPopupAction?.popup?.multiPageMenuRenderer?.header?.activeAccountHeaderRenderer?.toAccountInfo()
            }
            if (info != null) {
                _accountState.value = _accountState.value.copy(
                    displayName = info.name.takeIf { it.isNotBlank() } ?: _accountState.value.displayName,
                    channelHandle = info.channelHandle ?: _accountState.value.channelHandle,
                    avatarUrl = info.thumbnailUrl ?: _accountState.value.avatarUrl,
                )
            }
        }
    }

    private fun clearToAnonymous(clearSavedStore: Boolean) {
        if (clearSavedStore) store.clear()
        val innerTube = clientProvider.innerTube
        val visitor = innerTube.sessionSnapshot().visitorData
        innerTube.replaceSession(
            cookie = null,
            visitorData = visitor,
            dataSyncId = null,
            authUser = "0",
            useLoginForBrowse = false,
            delegatedSessionId = null,
        )
        _accountState.value = YouTubeAccountUiState(isSignedIn = false)
    }

    companion object {
        /**
         * Splits one or more HTTP Cookie header strings, removes malformed/empty pairs,
         * and deduplicates by cookie name while preserving the first (highest-priority) value.
         * Never logs cookie contents.
         */
        fun sanitizeAndMergeCookies(vararg headers: String?): String {
            val merged = LinkedHashMap<String, String>()
            for (header in headers) {
                if (header.isNullOrBlank()) continue
                val stripped = header.trim()
                    .removePrefix("Cookie:")
                    .removePrefix("cookie:")
                    .trim()
                stripped.split(';').forEach { segment ->
                    val pair = segment.trim()
                    val eqIdx = pair.indexOf('=')
                    if (eqIdx <= 0 || eqIdx >= pair.lastIndex) return@forEach
                    val name = pair.substring(0, eqIdx).trim()
                    val value = pair.substring(eqIdx + 1).trim()
                    if (name.isEmpty() || value.isEmpty()) return@forEach
                    if (!merged.containsKey(name)) {
                        merged[name] = value
                    }
                }
            }
            return merged.entries.joinToString("; ") { (k, v) -> "$k=$v" }
        }
    }
}
