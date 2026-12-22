package com.example.data.remote

import android.content.Context
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

/**
 * Persistent [PlayerConfigRepository] backed by SharedPreferences and pointing to
 * MetrolistGroup/faraday's official GitHub Releases asset (`player_configs.json`),
 * matching the exact host/path allowlist enforced by InnerTubeX v0.14.0's
 * `RemotePlayerConfigStore.validatedSourceUrlOrNull(...)`.
 *
 * Notice: Faraday release assets are immutable snapshots tagged `player-<hash>`.
 * [refreshLatestReleaseUrl] queries GitHub's latest release metadata once during prewarm
 * (with graceful offline fallback) so the store tracks newly validated player scripts
 * without ever hardcoding credentials or fabricating cipher configs.
 */
class SharedPrefsPlayerConfigRepository(
    context: Context,
) : PlayerConfigRepository {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var enabledFlag: Boolean = prefs.getBoolean(KEY_ENABLED, true)

    @Volatile
    private var sourceUrlValue: String = prefs.getString(KEY_SOURCE_URL, DEFAULT_FARADAY_URL)
        ?.takeIf { isAllowlistedFaradayUrl(it) }
        ?: DEFAULT_FARADAY_URL

    override val enabled: Boolean
        get() = enabledFlag

    override val sourceUrl: String
        get() = sourceUrlValue

    override val defaultSourceUrl: String
        get() = DEFAULT_FARADAY_URL

    override var cachedJson: String
        get() = prefs.getString(KEY_CACHED_JSON, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_CACHED_JSON, value).apply()
        }

    override var cachedAtMs: Long
        get() = prefs.getLong(KEY_CACHED_AT_MS, 0L)
        set(value) {
            prefs.edit().putLong(KEY_CACHED_AT_MS, value).apply()
        }

    override var cachedSourceUrl: String
        get() = prefs.getString(KEY_CACHED_SOURCE_URL, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_CACHED_SOURCE_URL, value).apply()
        }

    override var cachedEtag: String
        get() = prefs.getString(KEY_CACHED_ETAG, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_CACHED_ETAG, value).apply()
        }

    fun setEnabled(enabled: Boolean) {
        enabledFlag = enabled
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun updateSourceUrl(url: String): Boolean {
        if (!isAllowlistedFaradayUrl(url)) return false
        sourceUrlValue = url
        prefs.edit().putString(KEY_SOURCE_URL, url).apply()
        return true
    }

    /**
     * Counts cached player hash entries from `player_configs.json` (best-effort, non-throwing).
     */
    fun cachedEntryCount(): Int = runCatching {
        val raw = cachedJson
        if (raw.isBlank()) return 0
        val root = json.parseToJsonElement(raw).jsonObject
        root["players"]?.jsonObject?.size ?: 0
    }.getOrDefault(0)

    /**
     * Resolves the latest allowlisted Faraday `player_configs.json` release asset URL.
     * Returns the resolved URL if updated/available, or null if offline or unchanged.
     */
    suspend fun refreshLatestReleaseUrl(httpClient: HttpClient): String? = runCatching {
        val response = httpClient.get(FARADAY_LATEST_RELEASE_API) {
            header("Accept", "application/vnd.github+json")
            header("User-Agent", "AuraMusicPlayer/1.0")
        }
        if (response.status != HttpStatusCode.OK) return@runCatching null
        val root = json.parseToJsonElement(response.bodyAsText()).jsonObject
        val assets = root["assets"]?.jsonArray ?: return@runCatching null
        val downloadUrl = assets.firstNotNullOfOrNull { element ->
            val obj = element.jsonObject
            val name = obj["name"]?.jsonPrimitive?.content
            if (name == "player_configs.json") {
                obj["browser_download_url"]?.jsonPrimitive?.content
            } else {
                null
            }
        } ?: return@runCatching null
        if (isAllowlistedFaradayUrl(downloadUrl)) {
            updateSourceUrl(downloadUrl)
            downloadUrl
        } else {
            null
        }
    }.getOrNull()

    companion object {
        private const val PREFS_NAME = "aura_faraday_player_config"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_SOURCE_URL = "source_url"
        private const val KEY_CACHED_JSON = "cached_json"
        private const val KEY_CACHED_AT_MS = "cached_at_ms"
        private const val KEY_CACHED_SOURCE_URL = "cached_source_url"
        private const val KEY_CACHED_ETAG = "cached_etag"

        const val FARADAY_LATEST_RELEASE_API =
            "https://api.github.com/repos/MetrolistGroup/faraday/releases/latest"

        /**
         * Verified live Faraday release asset matching InnerTubeX v0.14.0's strict allowlist:
         * host == github.com, path starts with `/MetrolistGroup/faraday/releases/download/`,
         * and ends with `/player_configs.json`.
         */
        const val DEFAULT_FARADAY_URL =
            "https://github.com/MetrolistGroup/faraday/releases/download/player-acae4f3e/player_configs.json"

        fun isAllowlistedFaradayUrl(url: String): Boolean {
            val trimmed = url.trim()
            if (!trimmed.startsWith("https://")) return false
            val withoutQuery = trimmed.substringBefore('?')
            return withoutQuery.startsWith("https://github.com/MetrolistGroup/faraday/releases/download/") &&
                withoutQuery.endsWith("/player_configs.json")
        }
    }
}
