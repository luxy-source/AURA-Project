package com.example.data.remote

import android.util.Log
import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.InnerTubeLogEvent
import com.metrolist.innertubex.InnerTubeLogLevel
import com.metrolist.innertubex.InnerTubeLogger
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.TokenProvider
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import com.metrolist.innertubex.extraction.strategy.PoTokenProviderKind
import com.metrolist.innertubex.models.YouTubeLocale
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import java.util.Locale
import java.util.concurrent.TimeUnit

data class ExtractionInitStatus(
    val configStoreReady: Boolean = false,
    val configStoreMode: String = "disabled (watch-page fallback)",
    val tokenProviderConfigured: Boolean = false,
    val tokenProviderClass: String = "UnavailableTokenProvider",
    val tokenProviderCapabilities: Set<PoTokenProviderKind> = emptySet(),
    val tokenProviderUsesWebView: Boolean = false,
    val tokenProviderPrewarmed: Boolean = false,
    val tokenProviderPrewarmError: String? = null,
    val tokenProviderStatus: String = describeTokenProvider(
        injected = tokenProviderConfigured,
        className = tokenProviderClass,
        capabilities = tokenProviderCapabilities,
        usesWebView = tokenProviderUsesWebView,
    ),
    val cipherInitialized: Boolean = false,
    val ejsPrewarmed: Boolean = false,
    val extractorPrewarmed: Boolean = false,
    val cipherInitError: String? = null,
    val ejsPrewarmError: String? = null,
    val extractorPrewarmError: String? = null,
    val lastInitError: String? = null,
) {
    fun toSanitizedSummary(): String =
        "configStore=$configStoreMode, cipherReady=$cipherInitialized, ejsReady=$ejsPrewarmed, " +
            "extractorPrewarmed=$extractorPrewarmed, tokenProviderConfigured=$tokenProviderConfigured, " +
            "tokenProvider=$tokenProviderStatus"

    companion object {
        fun describeTokenProvider(
            injected: Boolean,
            className: String,
            capabilities: Set<PoTokenProviderKind>,
            usesWebView: Boolean,
        ): String = when {
            !injected ->
                "$className (not configured; no PO-token provider supplied)"
            capabilities.isEmpty() ->
                "$className (injected, empty capabilities — treated as unavailable)"
            else ->
                "$className (configured; capabilities=$capabilities, usesWebView=$usesWebView)"
        }

        fun fromProvider(
            tokenProvider: TokenProvider?,
            configStoreReady: Boolean = false,
            tokenProviderPrewarmed: Boolean = false,
            tokenProviderPrewarmError: String? = null,
            cipherInitialized: Boolean = false,
            ejsPrewarmed: Boolean = false,
            extractorPrewarmed: Boolean = false,
            cipherInitError: String? = null,
            ejsPrewarmError: String? = null,
            extractorPrewarmError: String? = null,
            lastInitError: String? = null,
        ): ExtractionInitStatus {
            val injected = tokenProvider != null
            val caps = tokenProvider?.capabilities
            val capabilities = caps?.providers.orEmpty()
            val usesWebView = caps?.usesWebView == true
            val configured = injected && capabilities.isNotEmpty()
            val className = tokenProvider?.let { it::class.simpleName ?: "CustomTokenProvider" }
                ?: "UnavailableTokenProvider"
            return ExtractionInitStatus(
                configStoreReady = configStoreReady,
                tokenProviderConfigured = configured,
                tokenProviderClass = className,
                tokenProviderCapabilities = capabilities,
                tokenProviderUsesWebView = usesWebView,
                tokenProviderPrewarmed = tokenProviderPrewarmed,
                tokenProviderPrewarmError = tokenProviderPrewarmError,
                tokenProviderStatus = describeTokenProvider(
                    injected = injected,
                    className = className,
                    capabilities = capabilities,
                    usesWebView = usesWebView,
                ),
                cipherInitialized = cipherInitialized,
                ejsPrewarmed = ejsPrewarmed,
                extractorPrewarmed = extractorPrewarmed,
                cipherInitError = cipherInitError,
                ejsPrewarmError = ejsPrewarmError,
                extractorPrewarmError = extractorPrewarmError,
                lastInitError = lastInitError,
            )
        }
    }
}

/**
 * Owns the official InnerTubeX v0.14.0 extraction pipeline in documented dependency order:
 * HttpClient -> InnerTube -> RemotePlayerConfigStore -> YouTubeCipherService
 * -> YtConfigParserImpl -> InnerTubeExtractor.
 *
 * Accepts an optional host-owned [TokenProvider] implementation. InnerTubeX v0.14.0 does not
 * ship a built-in BotGuard / DroidGuard / iOS attestation minting provider (`UnavailableTokenProvider`
 * is internal and used automatically when [tokenProvider] is `null`). The actual provider state
 * and declared capabilities are reported via [initStatus].
 *
 * Security: All log messages are passed through [InnerTubeLogSanitizer] so signed stream URLs,
 * cookies, Authorization headers, and PO tokens are never written to Logcat.
 */
class InnerTubeXClientProvider(
    private val tokenProvider: TokenProvider? = null,
) {

    companion object {
        private const val TAG = "InnerTubeX"
    }

    private val _initStatus = MutableStateFlow(
        ExtractionInitStatus.fromProvider(tokenProvider = tokenProvider),
    )
    val initStatus: StateFlow<ExtractionInitStatus> = _initStatus.asStateFlow()

    val logger: InnerTubeLogger = object : InnerTubeLogger {
        override fun log(event: InnerTubeLogEvent) {
            val safeMessage = InnerTubeLogSanitizer.sanitize(event.message)
            val mediaTag = event.mediaId?.takeIf { it.isNotBlank() }?.let { " (videoId=$it)" } ?: ""
            val text = "[${event.tag}] $safeMessage$mediaTag"
            when (event.level) {
                InnerTubeLogLevel.ERROR -> Log.e(TAG, text)
                InnerTubeLogLevel.WARN -> Log.w(TAG, text)
                InnerTubeLogLevel.INFO -> Log.i(TAG, text)
                else -> Log.d(TAG, text)
            }
        }
    }

    val httpClient: HttpClient = HttpClient(OkHttp) {
        expectSuccess = false
        followRedirects = true
        engine {
            config {
                connectTimeout(15, TimeUnit.SECONDS)
                readTimeout(25, TimeUnit.SECONDS)
                writeTimeout(15, TimeUnit.SECONDS)
                followRedirects(true)
                followSslRedirects(true)
                retryOnConnectionFailure(true)
            }
        }
        install(HttpTimeout) {
            requestTimeoutMillis = 30_000L
            connectTimeoutMillis = 15_000L
            socketTimeoutMillis = 25_000L
        }
        install(ContentNegotiation) {
            json(
                Json {
                    ignoreUnknownKeys = true
                    isLenient = true
                    explicitNulls = false
                },
            )
        }
    }

    val innerTube: InnerTube = InnerTube(
        httpClient = httpClient,
        logger = logger,
    ).apply {
        val deviceLocale = Locale.getDefault()
        val gl = deviceLocale.country.takeIf { it.length == 2 } ?: "US"
        val hl = deviceLocale.language.takeIf { it.length == 2 } ?: "en"
        locale = YouTubeLocale(gl = gl, hl = hl)
    }

    /**
     * Explicit RemotePlayerConfigStore initialized using InnerTubeX's documented factory.
     * Uses PlayerConfigRepository.disabled() by default (no external config endpoint or Metroserver).
     */
    val configStore: RemotePlayerConfigStore = RemotePlayerConfigStore(
        httpClient = httpClient,
        repository = PlayerConfigRepository.disabled(),
        logger = logger,
    )

    /**
     * QuackJS-backed cipher deobfuscation & n-parameter transformation service.
     */
    val cipherService: YouTubeCipherService = YouTubeCipherService(
        httpClient = httpClient,
        remotePlayerConfigStore = configStore,
        logger = logger,
    )

    /**
     * YouTube player config & signature timestamp parser wired to RemotePlayerConfigStore + cipher.
     */
    val configParser: YtConfigParserImpl = YtConfigParserImpl(
        httpClient = httpClient,
        innerTube = innerTube,
        remotePlayerConfigStore = configStore,
        logger = logger,
        cipherService = cipherService,
    )

    /**
     * Stream extractor using InnerTubeX's default ContentAwareFallbackStrategy wired to the
     * extractor's live ClientHealthMonitor, and the injected [tokenProvider] (when null,
     * InnerTubeX v0.14.0 falls back to its internal UnavailableTokenProvider).
     */
    val extractor: InnerTubeExtractor = InnerTubeExtractor(
        configParser = configParser,
        cipherService = cipherService,
        innerTube = innerTube,
        tokenProvider = tokenProvider,
        logger = logger,
    )

    init {
        _initStatus.value = ExtractionInitStatus.fromProvider(
            tokenProvider = tokenProvider,
            configStoreReady = true,
        )
    }

    suspend fun prewarm() {
        var cipherReady = false
        var ejsReady = false
        var extractorReady = false
        var tokenPrewarmed = false
        var cipherError: String? = null
        var ejsError: String? = null
        var extractorError: String? = null
        var tokenError: String? = null

        runCatching { cipherService.initialize() }
            .onSuccess { cipherReady = true }
            .onFailure {
                cipherError = InnerTubeLogSanitizer.sanitize(it.message).ifBlank { it::class.simpleName ?: "ERROR" }
                Log.w(TAG, "Cipher initialize failed (separate from PO-token): $cipherError")
            }

        runCatching { cipherService.prewarmEjs() }
            .onSuccess { ejsReady = true }
            .onFailure {
                ejsError = InnerTubeLogSanitizer.sanitize(it.message).ifBlank { it::class.simpleName ?: "ERROR" }
                Log.w(TAG, "Cipher EJS prewarm skipped (separate from PO-token): $ejsError")
            }

        val provider = tokenProvider
        if (provider != null && provider.capabilities.providers.isNotEmpty()) {
            runCatching { provider.prewarm() }
                .onSuccess { tokenPrewarmed = true }
                .onFailure {
                    tokenError = InnerTubeLogSanitizer.sanitize(it.message).ifBlank { it::class.simpleName ?: "ERROR" }
                    Log.w(TAG, "TokenProvider prewarm failed: $tokenError")
                }
        }

        runCatching { extractor.prewarm() }
            .onSuccess { extractorReady = true }
            .onFailure {
                extractorError = InnerTubeLogSanitizer.sanitize(it.message).ifBlank { it::class.simpleName ?: "ERROR" }
                Log.w(TAG, "Extractor prewarm skipped: $extractorError")
            }

        val status = ExtractionInitStatus.fromProvider(
            tokenProvider = tokenProvider,
            configStoreReady = true,
            tokenProviderPrewarmed = tokenPrewarmed,
            tokenProviderPrewarmError = tokenError,
            cipherInitialized = cipherReady,
            ejsPrewarmed = ejsReady,
            extractorPrewarmed = extractorReady,
            cipherInitError = cipherError,
            ejsPrewarmError = ejsError,
            extractorPrewarmError = extractorError,
            lastInitError = cipherError?.let { "Cipher init: $it" }
                ?: ejsError?.let { "Cipher EJS prewarm: $it" }
                ?: tokenError?.let { "TokenProvider prewarm: $it" }
                ?: extractorError?.let { "Extractor prewarm: $it" },
        )
        _initStatus.value = status
        Log.i(TAG, "Init status: ${status.toSanitizedSummary()}")
    }

    suspend fun disposeAsync() {
        tokenProvider?.let { provider ->
            runCatching { provider.close() }
        }
        runCatching { cipherService.dispose() }
        close()
    }

    fun close() {
        runCatching { innerTube.close() }
        runCatching { httpClient.close() }
    }
}
