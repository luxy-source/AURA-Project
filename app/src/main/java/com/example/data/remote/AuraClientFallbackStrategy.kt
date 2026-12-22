package com.example.data.remote

import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.strategy.ClientFallbackStrategy
import com.metrolist.innertubex.extraction.strategy.ClientFailureKind
import com.metrolist.innertubex.extraction.strategy.ClientHealthMonitor
import com.metrolist.innertubex.extraction.strategy.ClientHealthScope
import com.metrolist.innertubex.extraction.strategy.ClientSelectionRequest
import com.metrolist.innertubex.extraction.strategy.ClientSelectionResult
import com.metrolist.innertubex.extraction.strategy.ContentAwareFallbackStrategy
import com.metrolist.innertubex.models.YouTubeClient
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

/**
 * Snapshot of the most recent client selection pass for the Diagnostics screen.
 */
data class ClientSelectionTelemetry(
    val candidates: List<String> = emptyList(),
    val rejectedSummary: List<String> = emptyList(),
    val authenticated: Boolean = false,
    val availablePoTokenCount: Int = 0,
    val timestampMs: Long = 0L,
)

/**
 * Session-scoped [ClientHealthMonitor] (since InnerTubeX v0.14.0's `InMemoryClientHealthMonitor`
 * is `internal` to the library module). Tracks short-term per-client successes/failures for the
 * active session generation so flaky clients are automatically deprioritized without hiding them.
 */
class AuraClientHealthMonitor(
    private val sessionKeyProvider: () -> String,
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val penaltyDecayMs: Long = 3 * 60_000L,
) : ClientHealthMonitor {

    private data class Key(val session: String, val clientId: String, val scope: ClientHealthScope?)
    private data class Entry(val penalty: Int, val updatedAtMs: Long)

    private val entries = ConcurrentHashMap<Key, Entry>()

    override fun scoreAdjustment(clientId: String, scope: ClientHealthScope?): Int {
        val key = Key(sessionKeyProvider(), clientId, scope)
        val entry = entries[key] ?: return 0
        if (clockMs() - entry.updatedAtMs >= penaltyDecayMs) {
            entries.remove(key)
            return 0
        }
        return -entry.penalty
    }

    override fun recordSuccess(clientId: String, scope: ClientHealthScope?) {
        val key = Key(sessionKeyProvider(), clientId, scope)
        entries.remove(key)
    }

    override fun recordFailure(
        clientId: String,
        kind: ClientFailureKind,
        scope: ClientHealthScope?,
    ) {
        val weight = when (kind) {
            ClientFailureKind.MEDIA_FORBIDDEN -> 25
            ClientFailureKind.TOKEN -> 20
            ClientFailureKind.PLAYABILITY -> 15
            ClientFailureKind.MEDIA_FAILURE -> 12
            ClientFailureKind.PLAYER_REQUEST -> 10
        }
        val key = Key(sessionKeyProvider(), clientId, scope)
        val now = clockMs()
        entries.compute(key) { _, prev ->
            val base = if (prev != null && now - prev.updatedAtMs < penaltyDecayMs) prev.penalty else 0
            Entry(penalty = (base + weight).coerceAtMost(80), updatedAtMs = now)
        }
    }
}

/**
 * Wraps InnerTubeX v0.14.0's official [ContentAwareFallbackStrategy] without altering its
 * attestation/safety gates or fabricating PO tokens. Records transparent telemetry on every
 * selection pass so the Diagnostics UI accurately reflects client eligibility.
 */
class AuraClientFallbackStrategy(
    private val delegate: ClientFallbackStrategy,
) : ClientFallbackStrategy {

    constructor(
        clientHealthMonitor: ClientHealthMonitor,
    ) : this(
        delegate = ContentAwareFallbackStrategy(clientHealthMonitor),
    )

    private val _lastTelemetry = AtomicReference(ClientSelectionTelemetry())
    val lastTelemetry: ClientSelectionTelemetry
        get() = _lastTelemetry.get()

    override fun resolveClients(hints: ContentHints): List<YouTubeClient> =
        delegate.resolveClients(hints)

    override fun selectClients(request: ClientSelectionRequest): ClientSelectionResult {
        val result = delegate.selectClients(request)
        val candidates = result.candidates.map { selected ->
            selected.manifest?.id ?: selected.client.clientName
        }
        val rejected = result.rejected.map { rej ->
            val reason = rej.reasons.joinToString("+").ifBlank { "excluded" }
            "${rej.manifest.id}($reason)"
        }
        _lastTelemetry.set(
            ClientSelectionTelemetry(
                candidates = candidates,
                rejectedSummary = rejected,
                authenticated = request.authenticated,
                availablePoTokenCount = request.availablePoTokenProviders.size,
                timestampMs = System.currentTimeMillis(),
            ),
        )
        return result
    }
}

/**
 * Cooldown guard for InnerTubeX v0.14.0's manual-only `TVHTML5_SAMSUNG` anonymous client.
 *
 * Per `PlaybackClientCatalog`:
 * "Tokenless direct audio passed anonymous normal and made-for-kids samples and 90-second
 * playback with seeks (November 2026). Media is forbidden until pre-roll ads would end,
 * 6-30 seconds after the player response, so extraction waits. Manual only: too slow to
 * start automatically."
 *
 * This guard allows a real secondary anonymous fallback pass when all fast automatic clients
 * fail with auth/unplayable/format errors, while preventing repeated 35s waits if YouTube
 * consistently blocks the session/IP on `TVHTML5_SAMSUNG`.
 */
class TvSamsungFallbackGuard(
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val failureCooldownMs: Long = 5 * 60_000L,
    private val maxConsecutiveSessionFailures: Int = 2,
) {
    private val failedVideoCooldowns = ConcurrentHashMap<String, Long>()

    @Volatile
    private var consecutiveFailures: Int = 0

    @Volatile
    private var sessionCooldownUntilMs: Long = 0L

    fun shouldAttempt(videoId: String): Boolean {
        val now = clockMs()
        if (now < sessionCooldownUntilMs) return false
        val videoUntil = failedVideoCooldowns[videoId] ?: return true
        return now >= videoUntil
    }

    fun recordSuccess() {
        consecutiveFailures = 0
        sessionCooldownUntilMs = 0L
    }

    fun recordFailure(videoId: String) {
        val now = clockMs()
        failedVideoCooldowns[videoId] = now + failureCooldownMs
        val count = ++consecutiveFailures
        if (count >= maxConsecutiveSessionFailures) {
            sessionCooldownUntilMs = now + failureCooldownMs
        }
    }

    fun reset() {
        failedVideoCooldowns.clear()
        consecutiveFailures = 0
        sessionCooldownUntilMs = 0L
    }

    companion object {
        const val CLIENT_ID = "TVHTML5_SAMSUNG"
    }
}
