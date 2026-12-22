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
import com.metrolist.innertubex.extraction.strategy.ClientHealthMonitor
import com.example.data.remote.potoken.BotGuardRuntimeStatus
import com.example.data.remote.potoken.PoTokenProviderTelemetry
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import java.util.Locale
import java.util.concurrent.TimeUnit

data class DiagnosticLogEntry(
    val timestampMs: Long,
    val level: String,
    val tag: String,
    val videoId: String?,
    val message: String,
)

data class SanitizedSessionStatus(
    val locale: String = "US/en",
    val authenticated: Boolean = false,
    val hasSapCookieAuth: Boolean = false,
    val hasVisitorData: Boolean = false,
    val hasDataSyncId: Boolean = false,
    val useLoginForBrowse: Boolean = false,
    val regionOverrideActive: Boolean = false,
    val sessionGeneration: Long = 0L,
) {
    fun toSummaryString(): String =
        "auth=${if (authenticated) "SIGNED_IN" else "ANONYMOUS"}, " +
            "sapisid=${if (hasSapCookieAuth) "PRESENT" else "NONE"}, " +
            "visitorData=${if (hasVisitorData) "PRESENT" else "NONE"}, " +
            "locale=$locale, gen=$sessionGeneration"
}

enum class SubsystemHealthStatus(val label: String) {
    READY("READY"),
    UNAVAILABLE("UNAVAILABLE"),
    NOT_CONFIGURED("NOT_CONFIGURED"),
    AUTHENTICATION_REQUIRED("AUTHENTICATION_REQUIRED"),
    FAILED("FAILED"),
    NOT_REQUIRED("NOT_REQUIRED"),
}

data class ExtractionInitStatus(
    val configStoreReady: Boolean = false,
    val configStoreEnabled: Boolean = false,
    val configStoreEntryCount: Int = 0,
    val configStoreMode: String = "disabled (watch-page fallback)",
    val tokenProviderConfigured: Boolean = false,
    val tokenProviderClass: String = "UnavailableTokenProvider",
    val tokenProviderCapabilities: Set<PoTokenProviderKind> = emptySet(),
    val tokenProviderUsesWebView: Boolean = false,
    val tokenProviderPrewarmed: Boolean = false,
    val tokenProviderPrewarmError: String? = null,
    val poTokenTelemetry: PoTokenProviderTelemetry? = null,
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
    fun cipherHealth(): SubsystemHealthStatus = when {
        cipherInitialized && ejsPrewarmed -> SubsystemHealthStatus.READY
        cipherInitialized -> SubsystemHealthStatus.READY
        cipherInitError != null -> SubsystemHealthStatus.FAILED
        else -> SubsystemHealthStatus.UNAVAILABLE
    }

    fun playerConfigHealth(): SubsystemHealthStatus = when {
        configStoreReady -> SubsystemHealthStatus.READY
        configStoreEnabled && extractorPrewarmed -> SubsystemHealthStatus.READY
        configStoreEnabled -> SubsystemHealthStatus.UNAVAILABLE
        else -> SubsystemHealthStatus.NOT_CONFIGURED
    }

    fun poTokenHealth(): SubsystemHealthStatus {
        if (!tokenProviderConfigured) return SubsystemHealthStatus.NOT_CONFIGURED
        val tel = poTokenTelemetry
        if (tel != null) {
            return when (tel.runtimeStatus) {
                BotGuardRuntimeStatus.READY -> SubsystemHealthStatus.READY
                BotGuardRuntimeStatus.PREWARMING,
                BotGuardRuntimeStatus.UNINITIALIZED,
                -> SubsystemHealthStatus.UNAVAILABLE
                BotGuardRuntimeStatus.CHALLENGE_FAILED,
                BotGuardRuntimeStatus.INIT_FAILED,
                BotGuardRuntimeStatus.WEBVIEW_ERROR,
                BotGuardRuntimeStatus.COOLDOWN,
                -> SubsystemHealthStatus.FAILED
                BotGuardRuntimeStatus.SERVICE_UNAVAILABLE,
                BotGuardRuntimeStatus.CLOSED,
                -> SubsystemHealthStatus.UNAVAILABLE
            }
        }
        return when {
            tokenProviderPrewarmError != null -> SubsystemHealthStatus.FAILED
            tokenProviderPrewarmed -> SubsystemHealthStatus.READY
            else -> SubsystemHealthStatus.UNAVAILABLE
        }
    }

    fun cipherSummary(): String = when {
        cipherInitialized && ejsPrewarmed -> "READY (QuackJS + EJS prewarmed)"
        cipherInitialized && ejsPrewarmError != null -> "PARTIAL (QuackJS ready; EJS error: $ejsPrewarmError)"
        cipherInitialized -> "READY (QuackJS initialized; EJS lazy)"
        cipherInitError != null -> "FAILED ($cipherInitError)"
        else -> "PENDING / NOT_INITIALIZED"
    }

    fun playerConfigSummary(): String = buildString {
        append(
            when {
                configStoreReady -> "READY ($configStoreEntryCount cached entries)"
                configStoreEnabled -> "FALLBACK (watch-page; remote cache pending)"
                else -> "NOT_CONFIGURED (watch-page fallback)"
            },
        )
        append(" [")
        append(configStoreMode)
        append("], extractorPrewarm=")
        append(
            when {
                extractorPrewarmed -> "OK"
                extractorPrewarmError != null -> "ERR($extractorPrewarmError)"
                else -> "PENDING"
            },
        )
    }

    fun toSanitizedSummary(): String =
        "configStore=${playerConfigHealth().label}($configStoreMode), cipherReady=$cipherInitialized, ejsReady=$ejsPrewarmed, " +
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
            configStoreEnabled: Boolean = false,
            configStoreEntryCount: Int = 0,
            configStoreMode: String = "disabled (watch-page fallback)",
            tokenProviderPrewarmed: Boolean = false,
            tokenProviderPrewarmError: String? = null,
            poTokenTelemetry: PoTokenProviderTelemetry? = null,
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
            val baseStatus = describeTokenProvider(
                injected = injected,
                className = className,
                capabilities = capabilities,
                usesWebView = usesWebView,
            )
            val fullStatus = if (poTokenTelemetry != null && configured) {
                "$baseStatus · ${poTokenTelemetry.toSanitizedSummary()}"
            } else {
                baseStatus
            }
            return ExtractionInitStatus(
                configStoreReady = configStoreReady,
                configStoreEnabled = configStoreEnabled,
                configStoreEntryCount = configStoreEntryCount,
                configStoreMode = configStoreMode,
                tokenProviderConfigured = configured,
                tokenProviderClass = className,
                tokenProviderCapabilities = capabilities,
                tokenProviderUsesWebView = usesWebView,
                tokenProviderPrewarmed = tokenProviderPrewarmed,
                tokenProviderPrewarmError = tokenProviderPrewarmError,
                poTokenTelemetry = poTokenTelemetry,
                tokenProviderStatus = fullStatus,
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
 * Accepts an optional host-owned [TokenProvider] implementation (wired to AURA's
 * `AndroidTokenProvider` -> `RemotePoTokenMinter` -> `:potoken` `PoTokenService` ->
 * `BotGuardPoTokenMinter`). Actual provider state, capabilities, and sanitized runtime
 * telemetry are reported via [initStatus].
 *
 * Security: All log messages are passed through [InnerTubeLogSanitizer] so signed stream URLs,
 * cookies, Authorization headers, personal data, and PO tokens are never written to Logcat or
 * stored in the in-app diagnostics log buffer.
 */
class InnerTubeXClientProvider(
    private val tokenProvider: TokenProvider? = null,
    private val playerConfigRepository: PlayerConfigRepository = PlayerConfigRepository.disabled(),
    private val poTokenTelemetryProvider: (() -> PoTokenProviderTelemetry?)? = null,
) {

    companion object {
        private const val TAG = "InnerTubeX"
        private const val MAX_DIAGNOSTIC_LOGS = 160
    }

    private fun describeConfigMode(): String = when {
        !playerConfigRepository.enabled -> "disabled (watch-page fallback)"
        playerConfigRepository is SharedPrefsPlayerConfigRepository -> "Faraday persistent store"
        else -> "custom repository"
    }

    private fun currentConfigEntryCount(): Int =
        (playerConfigRepository as? SharedPrefsPlayerConfigRepository)?.cachedEntryCount() ?: 0

    private fun isConfigCacheReady(): Boolean =
        playerConfigRepository.enabled && playerConfigRepository.cachedJson.isNotBlank()

    private val _initStatus = MutableStateFlow(
        ExtractionInitStatus.fromProvider(
            tokenProvider = tokenProvider,
            configStoreReady = isConfigCacheReady(),
            configStoreEnabled = playerConfigRepository.enabled,
            configStoreEntryCount = currentConfigEntryCount(),
            configStoreMode = describeConfigMode(),
        ),
    )
    val initStatus: StateFlow<ExtractionInitStatus> = _initStatus.asStateFlow()

    private val _diagnosticLogs = MutableStateFlow<List<DiagnosticLogEntry>>(emptyList())
    val diagnosticLogs: StateFlow<List<DiagnosticLogEntry>> = _diagnosticLogs.asStateFlow()

    private val prewarmMutex = Mutex()

    fun recordDiagnosticEvent(
        level: String,
        tag: String,
        message: String,
        videoId: String? = null,
    ) {
        val safeMessage = InnerTubeLogSanitizer.sanitize(message, maxLength = 420)
        if (safeMessage.isBlank()) return
        val safeTag = InnerTubeLogSanitizer.sanitize(tag, maxLength = 48).ifBlank { TAG }
        val safeVideoId = videoId?.takeIf { AudioStreamResolver.isValidVideoId(it) }
        val entry = DiagnosticLogEntry(
            timestampMs = System.currentTimeMillis(),
            level = level.uppercase(),
            tag = safeTag,
            videoId = safeVideoId,
            message = safeMessage,
        )
        _diagnosticLogs.update { current ->
            (listOf(entry) + current).take(MAX_DIAGNOSTIC_LOGS)
        }
    }

    fun clearDiagnosticLogs() {
        _diagnosticLogs.value = emptyList()
    }

    val logger: InnerTubeLogger = object : InnerTubeLogger {
        override fun log(event: InnerTubeLogEvent) {
            val safeMessage = InnerTubeLogSanitizer.sanitize(event.message, maxLength = 420)
            val mediaTag = event.mediaId?.takeIf { it.isNotBlank() }?.let { " (videoId=$it)" } ?: ""
            val text = "[${event.tag}] $safeMessage$mediaTag"
            when (event.level) {
                InnerTubeLogLevel.ERROR -> Log.e(TAG, text)
                InnerTubeLogLevel.WARN -> Log.w(TAG, text)
                InnerTubeLogLevel.INFO -> Log.i(TAG, text)
                else -> Log.d(TAG, text)
            }
            recordDiagnosticEvent(
                level = event.level.name,
                tag = event.tag,
                message = safeMessage,
                videoId = event.mediaId,
            )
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
     * Explicit RemotePlayerConfigStore wired to the host [playerConfigRepository]
     * (Faraday persistent store when provided via AuraApplication; disabled only in unit fallbacks).
     */
    val configStore: RemotePlayerConfigStore = RemotePlayerConfigStore(
        httpClient = httpClient,
        repository = playerConfigRepository,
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

    val clientHealthMonitor: ClientHealthMonitor = AuraClientHealthMonitor(
        sessionKeyProvider = { innerTube.sessionSnapshot().generation.toString() },
    )

    val fallbackStrategy: AuraClientFallbackStrategy = AuraClientFallbackStrategy(
        clientHealthMonitor = clientHealthMonitor,
    )

    /**
     * Stream extractor using [AuraClientFallbackStrategy] (delegating directly to InnerTubeX's
     * official ContentAwareFallbackStrategy) wired to the shared [clientHealthMonitor] and optional
     * [tokenProvider] (when null, InnerTubeX v0.14.0 falls back to its internal UnavailableTokenProvider).
     */
    val extractor: InnerTubeExtractor = InnerTubeExtractor(
        configParser = configParser,
        cipherService = cipherService,
        innerTube = innerTube,
        fallbackStrategy = fallbackStrategy,
        tokenProvider = tokenProvider,
        clientHealthMonitor = clientHealthMonitor,
        logger = logger,
    )

    init {
        refreshConfigStatus()
    }

    fun refreshConfigStatus() {
        val tel = poTokenTelemetryProvider?.invoke()
        _initStatus.update { current ->
            val baseStatus = ExtractionInitStatus.describeTokenProvider(
                injected = tokenProvider != null,
                className = current.tokenProviderClass,
                capabilities = current.tokenProviderCapabilities,
                usesWebView = current.tokenProviderUsesWebView,
            )
            current.copy(
                configStoreReady = isConfigCacheReady(),
                configStoreEnabled = playerConfigRepository.enabled,
                configStoreEntryCount = currentConfigEntryCount(),
                configStoreMode = describeConfigMode(),
                poTokenTelemetry = tel,
                tokenProviderStatus = if (tel != null && current.tokenProviderConfigured) {
                    "$baseStatus · ${tel.toSanitizedSummary()}"
                } else {
                    baseStatus
                },
            )
        }
    }

    fun getSanitizedSessionStatus(): SanitizedSessionStatus {
        val snap = innerTube.sessionSnapshot()
        val hasSap = runCatching { innerTube.hasSapCookieAuth(snap) }.getOrDefault(false)
        val hasCookie = !snap.cookie.isNullOrBlank() || hasSap
        return SanitizedSessionStatus(
            locale = "${snap.locale.gl}/${snap.locale.hl}",
            authenticated = hasCookie,
            hasSapCookieAuth = hasSap,
            hasVisitorData = !snap.visitorData.isNullOrBlank(),
            hasDataSyncId = !snap.dataSyncId.isNullOrBlank(),
            useLoginForBrowse = snap.useLoginForBrowse,
            regionOverrideActive = snap.regionOverrideActive,
            sessionGeneration = snap.generation,
        )
    }

    suspend fun prewarm() = prewarmMutex.withLock {
        var cipherReady = false
        var ejsReady = false
        var extractorReady = false
        var tokenPrewarmed = false
        var cipherError: String? = null
        var ejsError: String? = null
        var extractorError: String? = null
        var tokenError: String? = null

        // Best-effort refresh of latest allowlisted MetrolistGroup/faraday player_configs.json release URL
        if (playerConfigRepository is SharedPrefsPlayerConfigRepository && playerConfigRepository.enabled) {
            val latestUrl = playerConfigRepository.refreshLatestReleaseUrl(httpClient)
            if (latestUrl != null) {
                recordDiagnosticEvent(
                    level = "INFO",
                    tag = "PlayerConfig",
                    message = "Updated Faraday release asset URL (allowlisted GitHub Release).",
                )
            }
        }

        runCatching { cipherService.initialize() }
            .onSuccess {
                cipherReady = true
                recordDiagnosticEvent("INFO", "CipherInit", "YouTubeCipherService initialized (QuackJS ready).")
            }
            .onFailure {
                cipherError = InnerTubeLogSanitizer.sanitize(it.message).ifBlank { it::class.simpleName ?: "ERROR" }
                Log.w(TAG, "Cipher initialize failed (separate from PO-token): $cipherError")
                recordDiagnosticEvent("WARN", "CipherInit", "Cipher initialize failed: $cipherError")
            }

        runCatching { cipherService.prewarmEjs() }
            .onSuccess {
                ejsReady = true
                recordDiagnosticEvent("INFO", "CipherEjs", "Cipher EJS prewarm succeeded.")
            }
            .onFailure {
                ejsError = InnerTubeLogSanitizer.sanitize(it.message).ifBlank { it::class.simpleName ?: "ERROR" }
                Log.w(TAG, "Cipher EJS prewarm skipped (separate from PO-token): $ejsError")
                recordDiagnosticEvent("WARN", "CipherEjs", "Cipher EJS prewarm failed/skipped: $ejsError")
            }

        // Run extractor prewarm FIRST so visitorData is populated before BotGuard PO-token prewarm.
        runCatching { extractor.prewarm() }
            .onSuccess {
                extractorReady = true
                recordDiagnosticEvent("INFO", "ExtractorPrewarm", "InnerTubeExtractor watch/player prewarm succeeded.")
            }
            .onFailure {
                extractorError = InnerTubeLogSanitizer.sanitize(it.message).ifBlank { it::class.simpleName ?: "ERROR" }
                Log.w(TAG, "Extractor prewarm skipped: $extractorError")
                recordDiagnosticEvent("WARN", "ExtractorPrewarm", "InnerTubeExtractor prewarm failed/skipped: $extractorError")
            }

        val currentVisitorData = innerTube.sessionSnapshot().visitorData
        val visitorPresent = !currentVisitorData.isNullOrBlank()
        recordDiagnosticEvent(
            level = if (visitorPresent) "INFO" else "WARN",
            tag = "VisitorData",
            message = "visitorData=${if (visitorPresent) "PRESENT" else "UNAVAILABLE"} after prewarm.",
        )

        val provider = tokenProvider
        if (provider != null && provider.capabilities.providers.isNotEmpty()) {
            val preTel = poTokenTelemetryProvider?.invoke()
            when {
                preTel?.runtimeStatus == BotGuardRuntimeStatus.READY -> {
                    tokenPrewarmed = true
                    recordDiagnosticEvent(
                        level = "INFO",
                        tag = "PoToken",
                        message = "TokenProvider already warm after extractor prewarm: ${preTel.toSanitizedSummary()}",
                    )
                }
                preTel != null && preTel.activeCooldownRemainingMs > 0L -> {
                    tokenPrewarmed = false
                    tokenError = "${preTel.lastErrorKind.code}: ${preTel.lastErrorMessage ?: "cooldown active"}"
                    recordDiagnosticEvent(
                        level = "WARN",
                        tag = "PoToken",
                        message = "Skipping redundant TokenProvider prewarm during cooldown: ${preTel.toSanitizedSummary()}",
                    )
                }
                else -> {
                    runCatching { provider.prewarm(currentVisitorData) }
                        .onSuccess {
                            val tel = poTokenTelemetryProvider?.invoke()
                            tokenPrewarmed = tel?.runtimeStatus == BotGuardRuntimeStatus.READY || (tel == null)
                            if (tel?.lastErrorMessage != null && !tokenPrewarmed) {
                                tokenError = "${tel.lastErrorKind.code}: ${tel.lastErrorMessage}"
                            }
                            recordDiagnosticEvent(
                                level = if (tokenPrewarmed) "INFO" else "WARN",
                                tag = "PoToken",
                                message = "TokenProvider prewarm finished (${provider::class.simpleName}): ${tel?.toSanitizedSummary() ?: "OK"}",
                            )
                        }
                        .onFailure {
                            tokenError = InnerTubeLogSanitizer.sanitize(it.message).ifBlank { it::class.simpleName ?: "ERROR" }
                            Log.w(TAG, "TokenProvider prewarm failed: $tokenError")
                            recordDiagnosticEvent("WARN", "PoToken", "TokenProvider prewarm failed: $tokenError")
                        }
                }
            }
        } else {
            recordDiagnosticEvent(
                "INFO",
                "PoToken",
                "No external TokenProvider configured; InnerTubeX uses internal UnavailableTokenProvider.",
            )
        }

        val status = ExtractionInitStatus.fromProvider(
            tokenProvider = tokenProvider,
            configStoreReady = isConfigCacheReady(),
            configStoreEnabled = playerConfigRepository.enabled,
            configStoreEntryCount = currentConfigEntryCount(),
            configStoreMode = describeConfigMode(),
            tokenProviderPrewarmed = tokenPrewarmed,
            tokenProviderPrewarmError = tokenError,
            poTokenTelemetry = poTokenTelemetryProvider?.invoke(),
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
