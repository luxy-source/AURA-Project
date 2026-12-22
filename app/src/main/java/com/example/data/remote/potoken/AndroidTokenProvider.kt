package com.example.data.remote.potoken

import android.util.Log
import com.example.data.remote.InnerTubeLogSanitizer
import com.metrolist.innertubex.extraction.PoTokenResult
import com.metrolist.innertubex.extraction.TokenProvider
import com.metrolist.innertubex.extraction.TokenProviderCapabilities
import com.metrolist.innertubex.extraction.strategy.PoTokenProviderKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

/**
 * Production Android [TokenProvider] implementation for InnerTubeX v0.14.0 backed by
 * [RemotePoTokenMinter] -> [PoTokenService] (`:potoken`) -> [BotGuardPoTokenMinter].
 *
 * Guarantees:
 * - Declares `WEB_BOTGUARD` + `WEBPAGE_ATTESTATION` capabilities with `usesWebView = true`.
 * - Deduplicates concurrent mint requests for the same `(videoId, sessionFingerprint)`.
 * - Stores minted tokens in memory only, bound to `visitorData` + auth cookie fingerprint,
 *   and respects expiration TTLs with a proactive safety margin.
 * - Applies bounded failure cooldown (30s -> 60s -> 120s -> 300s max) to avoid retry storms.
 * - Immediately invalidates incompatible cached tokens on account change / sign-out without
 *   touching unrelated player configuration caches.
 * - Never logs raw PO tokens, cookies, SAPISID, or visitorData.
 */
class AndroidTokenProvider(
    private val minterClient: PoTokenMinterClient,
    private val sessionCookieProvider: () -> String? = { null },
    private val visitorDataProvider: () -> String? = { null },
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val usesRemoteProcess: Boolean = true,
) : TokenProvider {

    override val capabilities: TokenProviderCapabilities = TokenProviderCapabilities(
        providers = setOf(
            PoTokenProviderKind.WEB_BOTGUARD,
            PoTokenProviderKind.WEBPAGE_ATTESTATION,
        ),
        usesWebView = true,
    )

    private data class CacheKey(
        val videoId: String,
        val sessionFingerprint: String,
    )

    private data class CachedPoToken(
        val result: PoTokenResult,
        val expiresAtMs: Long,
    )

    private val stateMutex = Mutex()
    private val tokenCache = ConcurrentHashMap<CacheKey, CachedPoToken>()
    private val inflight = ConcurrentHashMap<CacheKey, CompletableDeferred<PoTokenResult?>>()

    @Volatile
    private var activeSessionFingerprint: String? = null

    @Volatile
    private var integrityExpiresAtMs: Long = 0L

    @Volatile
    private var consecutiveFailures: Int = 0

    @Volatile
    private var cooldownUntilMs: Long = 0L

    @Volatile
    private var mintSuccessCount: Int = 0

    @Volatile
    private var mintFailureCount: Int = 0

    @Volatile
    private var closed: Boolean = false

    @Volatile
    private var lastStage: PoTokenStage = PoTokenStage.IDLE

    @Volatile
    private var firstFailingStage: PoTokenStage = PoTokenStage.IDLE

    @Volatile
    private var lastStageTimings: String = ""

    @Volatile
    private var lastStageTrace: String = ""

    @Volatile
    private var ipcConnected: Boolean = false

    private val _telemetry = MutableStateFlow(
        PoTokenProviderTelemetry(usesRemoteProcess = usesRemoteProcess),
    )
    val telemetry: StateFlow<PoTokenProviderTelemetry> = _telemetry.asStateFlow()

    init {
        if (minterClient is RemotePoTokenMinter) {
            minterClient.stageTraceListener = { trace ->
                if (trace.isNotBlank()) {
                    lastStageTrace = trace
                }
            }
            minterClient.stageListener = { stage, timings, connected ->
                lastStage = stage
                if (timings.isNotBlank()) {
                    lastStageTimings = timings
                }
                ipcConnected = connected
                emitTelemetry(_telemetry.value.runtimeStatus)
            }
        }
    }

    override suspend fun getPoToken(
        videoId: String,
        visitorData: String,
        cookie: String?,
    ): PoTokenResult? {
        if (closed) return null

        val effectiveVisitor = visitorData.ifBlank { visitorDataProvider().orEmpty() }
        if (effectiveVisitor.isBlank()) {
            recordFailure(
                kind = PoTokenErrorKind.UNAVAILABLE,
                status = BotGuardRuntimeStatus.INIT_FAILED,
                message = "No visitorData available for PO token minting",
                countAsFailure = false,
            )
            return null
        }

        val effectiveCookie = cookie?.takeIf { it.isNotBlank() } ?: sessionCookieProvider()?.takeIf { it.isNotBlank() }
        val sessionFp = PoTokenIpcProtocol.sessionFingerprint(effectiveVisitor, effectiveCookie)
        val cacheKey = CacheKey(videoId = videoId, sessionFingerprint = sessionFp)

        val now = clockMs()
        // Drop stale entries if session context changed.
        if (activeSessionFingerprint != null && activeSessionFingerprint != sessionFp) {
            clearCacheForSessionChange(sessionFp)
        }

        // Fast path: fresh in-memory cached token.
        tokenCache[cacheKey]?.let { cached ->
            if (cached.expiresAtMs > now + TOKEN_EXPIRY_SAFETY_MARGIN_MS) {
                return cached.result
            }
            tokenCache.remove(cacheKey)
        }

        // Respect active failure cooldown so we never spam WebView / Google endpoints.
        if (now < cooldownUntilMs) {
            emitTelemetry(BotGuardRuntimeStatus.COOLDOWN)
            return null
        }

        // Deduplicate concurrent requests for the exact same (videoId, sessionFingerprint).
        val ownedDeferred: CompletableDeferred<PoTokenResult?>
        val shouldExecute: Boolean
        stateMutex.withLock {
            if (closed) return null
            if (activeSessionFingerprint != null && activeSessionFingerprint != sessionFp) {
                clearCacheForSessionChange(sessionFp)
            }
            tokenCache[cacheKey]?.let { cached ->
                if (cached.expiresAtMs > clockMs() + TOKEN_EXPIRY_SAFETY_MARGIN_MS) {
                    return cached.result
                }
                tokenCache.remove(cacheKey)
            }
            val existing = inflight[cacheKey]
            if (existing != null) {
                ownedDeferred = existing
                shouldExecute = false
            } else {
                ownedDeferred = CompletableDeferred()
                inflight[cacheKey] = ownedDeferred
                shouldExecute = true
            }
        }

        if (!shouldExecute) {
            return ownedDeferred.await()
        }

        return try {
            val minted = minterClient.mintTokens(
                videoId = videoId,
                visitorData = effectiveVisitor,
                cookie = effectiveCookie,
                sessionFingerprint = sessionFp,
            )
            val playerToken = minted.playerRequestToken?.takeIf { it.isNotBlank() }
                ?: throw BotGuardChallengeException("BotGuard minter returned no player-request PO token")
            val streamingToken = minted.streamingDataToken?.takeIf { it.isNotBlank() }
                ?: throw BotGuardChallengeException("BotGuard minter returned no streaming-data PO token")
            val result = PoTokenResult(
                playerRequestToken = playerToken,
                streamingDataToken = streamingToken,
                visitorData = minted.visitorData,
            )
            val effectiveExpiry = computeTokenExpiryMs(minted.expiresAtMs)
            activeSessionFingerprint = sessionFp
            integrityExpiresAtMs = maxOf(integrityExpiresAtMs, minted.expiresAtMs)
            tokenCache[cacheKey] = CachedPoToken(result = result, expiresAtMs = effectiveExpiry)
            pruneExpiredCache()

            consecutiveFailures = 0
            cooldownUntilMs = 0L
            mintSuccessCount++
            lastStage = PoTokenStage.PO_TOKEN_GENERATION_SUCCESS
            firstFailingStage = PoTokenStage.IDLE
            if (minted.stageTimings.isNotBlank()) {
                lastStageTimings = minted.stageTimings
            }
            if (minted.stageTrace.isNotBlank()) {
                lastStageTrace = minted.stageTrace
            }
            firstFailingStage = PoTokenStage.IDLE
            emitTelemetry(
                status = BotGuardRuntimeStatus.READY,
                lastErrorKind = PoTokenErrorKind.NONE,
                lastErrorMessage = null,
            )
            ownedDeferred.complete(result)
            result
        } catch (ce: CancellationException) {
            ownedDeferred.cancel(ce)
            throw ce
        } catch (err: Throwable) {
            val (kind, status) = classifyError(err)
            extractStageMetadata(err)
            val safeMsg = InnerTubeLogSanitizer.sanitize(err.message, maxLength = 240)
                .ifBlank { err::class.simpleName ?: "BotGuard error" }
            recordFailure(
                kind = kind,
                status = status,
                message = safeMsg,
                countAsFailure = true,
            )
            ownedDeferred.complete(null)
            null
        } finally {
            inflight.remove(cacheKey, ownedDeferred)
        }
    }

    override suspend fun prewarm(visitorData: String?) {
        if (closed) return
        val effectiveVisitor = visitorData?.takeIf { it.isNotBlank() } ?: visitorDataProvider().orEmpty()
        if (effectiveVisitor.isBlank()) {
            Log.d(TAG, "Skipping PO token prewarm: visitorData not yet present")
            return
        }
        val effectiveCookie = sessionCookieProvider()?.takeIf { it.isNotBlank() }
        val sessionFp = PoTokenIpcProtocol.sessionFingerprint(effectiveVisitor, effectiveCookie)

        if (clockMs() < cooldownUntilMs) {
            emitTelemetry(BotGuardRuntimeStatus.COOLDOWN)
            return
        }

        emitTelemetry(BotGuardRuntimeStatus.PREWARMING)
        try {
            val expiresAt = minterClient.prewarm(
                visitorData = effectiveVisitor,
                cookie = effectiveCookie,
                sessionFingerprint = sessionFp,
            )
            activeSessionFingerprint = sessionFp
            integrityExpiresAtMs = expiresAt
            consecutiveFailures = 0
            cooldownUntilMs = 0L
            emitTelemetry(
                status = BotGuardRuntimeStatus.READY,
                lastErrorKind = PoTokenErrorKind.NONE,
                lastErrorMessage = null,
            )
            Log.i(TAG, "AndroidTokenProvider prewarmed (auth=${!effectiveCookie.isNullOrBlank()})")
        } catch (ce: CancellationException) {
            throw ce
        } catch (err: Throwable) {
            val (kind, status) = classifyError(err)
            extractStageMetadata(err)
            val safeMsg = InnerTubeLogSanitizer.sanitize(err.message, maxLength = 240)
                .ifBlank { err::class.simpleName ?: "BotGuard prewarm error" }
            recordFailure(
                kind = kind,
                status = status,
                message = safeMsg,
                countAsFailure = true,
            )
            Log.w(TAG, "PO token prewarm failed (${kind.code}): $safeMsg")
        }
    }

    override suspend fun invalidateAttestation() {
        stateMutex.withLock {
            tokenCache.clear()
            activeSessionFingerprint = null
            integrityExpiresAtMs = 0L
            consecutiveFailures = 0
            cooldownUntilMs = 0L
            firstFailingStage = PoTokenStage.IDLE
            emitTelemetry(
                status = if (closed) BotGuardRuntimeStatus.CLOSED else BotGuardRuntimeStatus.UNINITIALIZED,
                lastErrorKind = PoTokenErrorKind.NONE,
                lastErrorMessage = null,
            )
        }
        runCatching { minterClient.invalidate() }
    }

    override suspend fun close() {
        closed = true
        stateMutex.withLock {
            tokenCache.clear()
            inflight.entries.removeIf { (_, deferred) ->
                deferred.complete(null)
                true
            }
            activeSessionFingerprint = null
            integrityExpiresAtMs = 0L
            emitTelemetry(BotGuardRuntimeStatus.CLOSED)
        }
        runCatching { minterClient.close() }
    }

    fun currentTelemetry(): PoTokenProviderTelemetry = _telemetry.value.copy(
        cachedTokenCount = tokenCache.size,
        activeCooldownRemainingMs = (cooldownUntilMs - clockMs()).coerceAtLeast(0L),
        integrityExpiresAtMs = integrityExpiresAtMs,
        mintSuccessCount = mintSuccessCount,
        mintFailureCount = mintFailureCount,
        lastStage = lastStage,
        firstFailingStage = firstFailingStage,
        lastStageTimings = lastStageTimings,
        lastStageTrace = lastStageTrace,
        ipcConnected = ipcConnected,
    )

    private fun extractStageMetadata(err: Throwable) {
        when (err) {
            is BotGuardInitException -> {
                if (err.stage != PoTokenStage.IDLE) {
                    lastStage = err.stage
                    firstFailingStage = err.stage
                }
                if (err.stageTimings.isNotBlank()) lastStageTimings = err.stageTimings
                if (err.stageTrace.isNotBlank()) lastStageTrace = err.stageTrace
            }
            is BotGuardChallengeException -> {
                if (err.stage != PoTokenStage.IDLE) {
                    lastStage = err.stage
                    firstFailingStage = err.stage
                }
                if (err.stageTimings.isNotBlank()) lastStageTimings = err.stageTimings
                if (err.stageTrace.isNotBlank()) lastStageTrace = err.stageTrace
            }
            is PoTokenServiceException -> {
                if (err.stage != PoTokenStage.IDLE) {
                    lastStage = err.stage
                    firstFailingStage = err.stage
                }
                if (err.stageTimings.isNotBlank()) lastStageTimings = err.stageTimings
                if (err.stageTrace.isNotBlank()) lastStageTrace = err.stageTrace
            }
        }
    }

    private fun clearCacheForSessionChange(newFingerprint: String) {
        tokenCache.clear()
        activeSessionFingerprint = newFingerprint
        integrityExpiresAtMs = 0L
        consecutiveFailures = 0
        cooldownUntilMs = 0L
    }

    private fun pruneExpiredCache() {
        val now = clockMs()
        tokenCache.entries.removeIf { (_, entry) -> entry.expiresAtMs <= now }
        if (tokenCache.size > MAX_CACHED_TOKENS) {
            val overflow = tokenCache.size - MAX_CACHED_TOKENS
            tokenCache.keys.take(overflow).forEach { tokenCache.remove(it) }
        }
    }

    private fun computeTokenExpiryMs(integrityExpiresAtMs: Long): Long {
        val now = clockMs()
        val defaultCap = now + DEFAULT_TOKEN_CACHE_TTL_MS
        return if (integrityExpiresAtMs > now) {
            minOf(defaultCap, integrityExpiresAtMs)
        } else {
            defaultCap
        }
    }

    private fun classifyError(err: Throwable): Pair<PoTokenErrorKind, BotGuardRuntimeStatus> = when (err) {
        is BotGuardInitException -> err.errorKind to BotGuardRuntimeStatus.INIT_FAILED
        is BotGuardChallengeException -> PoTokenErrorKind.BOTGUARD_CHALLENGE to BotGuardRuntimeStatus.CHALLENGE_FAILED
        is PoTokenServiceException -> when (err.kind) {
            PoTokenErrorKind.BOTGUARD_INIT,
            PoTokenErrorKind.BOTGUARD_RUNTIME_UNAVAILABLE,
            PoTokenErrorKind.JS_BRIDGE_UNAVAILABLE,
            -> err.kind to BotGuardRuntimeStatus.INIT_FAILED
            PoTokenErrorKind.BOTGUARD_CHALLENGE -> err.kind to BotGuardRuntimeStatus.CHALLENGE_FAILED
            PoTokenErrorKind.WEBVIEW_CRASH -> err.kind to BotGuardRuntimeStatus.WEBVIEW_ERROR
            PoTokenErrorKind.SERVICE_DISCONNECTED -> err.kind to BotGuardRuntimeStatus.SERVICE_UNAVAILABLE
            PoTokenErrorKind.NETWORK,
            PoTokenErrorKind.TIMEOUT,
            PoTokenErrorKind.UNAVAILABLE,
            PoTokenErrorKind.NONE,
            -> err.kind to BotGuardRuntimeStatus.SERVICE_UNAVAILABLE
        }
        else -> PoTokenErrorKind.UNAVAILABLE to BotGuardRuntimeStatus.SERVICE_UNAVAILABLE
    }

    private fun recordFailure(
        kind: PoTokenErrorKind,
        status: BotGuardRuntimeStatus,
        message: String,
        countAsFailure: Boolean,
    ) {
        if (countAsFailure) {
            mintFailureCount++
            val streak = ++consecutiveFailures
            val cooldownMs = when {
                streak <= 1 -> BASE_COOLDOWN_MS
                streak == 2 -> BASE_COOLDOWN_MS * 2
                streak == 3 -> BASE_COOLDOWN_MS * 4
                else -> MAX_COOLDOWN_MS
            }.coerceAtMost(MAX_COOLDOWN_MS)
            cooldownUntilMs = clockMs() + cooldownMs
        }
        emitTelemetry(
            status = status,
            lastErrorKind = kind,
            lastErrorMessage = message,
        )
    }

    private fun emitTelemetry(
        status: BotGuardRuntimeStatus,
        lastErrorKind: PoTokenErrorKind = _telemetry.value.lastErrorKind,
        lastErrorMessage: String? = _telemetry.value.lastErrorMessage,
    ) {
        _telemetry.value = PoTokenProviderTelemetry(
            runtimeStatus = status,
            lastErrorKind = lastErrorKind,
            lastErrorMessage = lastErrorMessage,
            cachedTokenCount = tokenCache.size,
            activeCooldownRemainingMs = (cooldownUntilMs - clockMs()).coerceAtLeast(0L),
            integrityExpiresAtMs = integrityExpiresAtMs,
            mintSuccessCount = mintSuccessCount,
            mintFailureCount = mintFailureCount,
            usesRemoteProcess = usesRemoteProcess,
            lastStage = lastStage,
            firstFailingStage = firstFailingStage,
            lastStageTimings = lastStageTimings,
            lastStageTrace = lastStageTrace,
            ipcConnected = ipcConnected,
        )
    }

    companion object {
        private const val TAG = "AndroidTokenProvider"
        private const val DEFAULT_TOKEN_CACHE_TTL_MS = 20 * 60_000L
        private const val TOKEN_EXPIRY_SAFETY_MARGIN_MS = 60_000L
        private const val BASE_COOLDOWN_MS = 30_000L
        private const val MAX_COOLDOWN_MS = 5 * 60_000L
        private const val MAX_CACHED_TOKENS = 64
    }
}
