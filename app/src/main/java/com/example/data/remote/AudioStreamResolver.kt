package com.example.data.remote

import android.util.Log
import com.example.data.model.AudioQuality
import com.metrolist.innertubex.extraction.AudioQuality as ItxAudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.ExtractedStream
import com.metrolist.innertubex.extraction.StreamDiagnostics
import com.metrolist.innertubex.extraction.StreamExtractor
import com.metrolist.innertubex.extraction.StreamResolveException
import com.metrolist.innertubex.sabr.SabrBootstrap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

enum class StreamTransport(val badge: String) {
    DIRECT_PROGRESSIVE("DIRECT"),
    BOUNDED_RANGE("RANGE"),
    HLS("HLS"),
    SABR("SABR"),
}

enum class StreamErrorCategory {
    AUTHENTICATION_REQUIRED,
    PO_TOKEN_REQUIRED,
    PO_TOKEN_UNAVAILABLE,
    BOTGUARD_INIT_FAILURE,
    BOTGUARD_RUNTIME_UNAVAILABLE,
    JS_BRIDGE_UNAVAILABLE,
    BOTGUARD_CHALLENGE_FAILURE,
    CLIENT_UNAVAILABLE,
    TRACK_UNPLAYABLE,
    GEO_RESTRICTED,
    AGE_RESTRICTED,
    CONFIGURATION_ERROR,
    CIPHER_ERROR,
    NETWORK_ERROR,
    STREAM_EXPIRED,
    AUDIO_FORMAT_UNAVAILABLE,
    UNKNOWN_ERROR,
}

enum class StreamFailureStage(val label: String) {
    INVALID_VIDEO_ID("Video ID Validation"),
    CONFIG_OR_CIPHER("Player Config / Cipher"),
    PO_TOKEN_OR_ATTESTATION("PO Token / Attestation"),
    AUTH_REQUIRED("Authentication Required"),
    CONTENT_UNSUPPORTED("Content Unsupported"),
    PLAYER_EXTRACTION("Stream Extraction"),
    TRANSPORT_UNSUPPORTED("Transport Compatibility"),
    STREAM_OPEN("Stream Transport Open"),
    NETWORK("Network Connection"),
}

data class StreamDiagnosticSummary(
    val stage: StreamFailureStage,
    val reason: String,
    val attempts: List<String> = emptyList(),
    val usedAuthenticatedWatchPage: Boolean = false,
    val initStatusSummary: String? = null,
    val errorCategory: StreamErrorCategory = AudioStreamResolver.defaultCategoryForStage(stage),
) {
    fun formatForUser(baseMessage: String): String {
        val attemptsPart = if (attempts.isNotEmpty()) {
            val (skipped, executed) = attempts.partition {
                it.contains("(selection:", ignoreCase = true)
            }
            val ordered = executed + skipped
            val shown = ordered.take(MAX_DISPLAYED_ATTEMPTS).joinToString(", ")
            val hidden = ordered.size - MAX_DISPLAYED_ATTEMPTS
            val suffix = if (hidden > 0) " (+$hidden more)" else ""
            " · Tried: $shown$suffix"
        } else {
            ""
        }
        return "$baseMessage [${stage.label}: $reason$attemptsPart]"
    }

    companion object {
        const val MAX_DISPLAYED_ATTEMPTS = 8
    }
}

class StreamExtractionFailureException(
    val summary: StreamDiagnosticSummary,
    override val message: String,
    cause: Throwable? = null,
) : IllegalStateException(message, cause)

data class ResolvedAudioStream(
    val videoId: String,
    val transport: StreamTransport,
    val url: String,
    val headers: Map<String, String>,
    val mimeType: String?,
    val codecs: String?,
    val bitrateBps: Int?,
    val sampleRateHz: Int?,
    val contentLengthBytes: Long?,
    val requireBoundedRange: Boolean,
    val useRangeChunks: Boolean,
    val rangeChunkSizeBytes: Long,
    val sabrBootstrap: SabrBootstrap?,
    val clientName: String,
    val profileId: String,
    val itag: Int,
    val cachedAtMs: Long,
    val expiresAtMs: Long?,
) {
    val isExpired: Boolean
        get() {
            val exp = expiresAtMs
            val now = System.currentTimeMillis()
            return if (exp != null) now >= exp - 60_000L else (now - cachedAtMs) >= 45 * 60_000L
        }

    val qualityBadge: String
        get() {
            val codecLabel = when {
                codecs?.contains("opus", ignoreCase = true) == true -> "OPUS"
                codecs?.contains("mp4a", ignoreCase = true) == true -> "AAC"
                mimeType?.contains("webm", ignoreCase = true) == true -> "WEBM"
                mimeType?.contains("mp4", ignoreCase = true) == true -> "M4A"
                mimeType?.contains("mpegurl", ignoreCase = true) == true -> "HLS"
                else -> "AUDIO"
            }
            val kbps = bitrateBps?.takeIf { it > 0 }?.let { "${it / 1000}k" }
            return buildList {
                add(codecLabel)
                if (kbps != null) add(kbps)
                add(transport.badge)
            }.joinToString(" · ")
        }

    val schemeUri: String
        get() = AudioStreamResolver.buildTransportUri(videoId, transport)

    /**
     * Redacts signed stream URLs, headers, and SABR bootstrap tokens from accidental logging.
     */
    override fun toString(): String =
        "ResolvedAudioStream(videoId=$videoId, transport=$transport, client=$clientName, " +
            "profile=$profileId, itag=$itag, mime=$mimeType, codecs=$codecs, " +
            "boundedRange=$requireBoundedRange, rangeChunks=$useRangeChunks, " +
            "url=[REDACTED], headerCount=${headers.size}, hasSabr=${sabrBootstrap != null})"
}

/**
 * Resolves playable audio streams via InnerTubeX v0.14.0's StreamExtractor API.
 * - Validates videoId strictly before extraction.
 * - Supports DIRECT_PROGRESSIVE, BOUNDED_RANGE, HLS, and SABR transports.
 * - Reports exact failure stages with sanitized diagnostic summaries.
 * - Never logs signed URLs, cookies, or PO-token values.
 */
class AudioStreamResolver(
    private val extractor: StreamExtractor,
    private val initStatusProvider: () -> ExtractionInitStatus = { ExtractionInitStatus() },
    private val sessionStatusProvider: () -> SanitizedSessionStatus = { SanitizedSessionStatus() },
    private val diagnosticLogSink: ((level: String, tag: String, message: String, videoId: String?) -> Unit)? = null,
    private val tvSamsungFallbackGuard: TvSamsungFallbackGuard? = null,
    private val onConfigRefreshed: (() -> Unit)? = null,
) {
    private val cache = ConcurrentHashMap<String, ResolvedAudioStream>()
    private val inflightLocks = ConcurrentHashMap<String, Mutex>()
    private val traceCounter = AtomicLong(0L)

    private val _extractionHistory = MutableStateFlow<List<ExtractionTraceRecord>>(emptyList())
    val extractionHistory: StateFlow<List<ExtractionTraceRecord>> = _extractionHistory.asStateFlow()

    private val _lastResolutionHealth = MutableStateFlow(SubsystemHealthStatus.NOT_REQUIRED)
    val lastResolutionHealth: StateFlow<SubsystemHealthStatus> = _lastResolutionHealth.asStateFlow()

    @Volatile
    private var preferredQuality: AudioQuality = AudioQuality.HIGH

    fun clearDiagnostics() {
        _extractionHistory.value = emptyList()
    }

    fun setPreferredQuality(quality: AudioQuality) {
        preferredQuality = quality
    }

    fun getCached(videoId: String): ResolvedAudioStream? {
        val entry = cache[videoId] ?: return null
        return if (entry.isExpired) {
            cache.remove(videoId)
            null
        } else {
            entry
        }
    }

    fun invalidate(videoId: String) {
        cache.remove(videoId)
    }

    fun clearCache(): Int {
        val count = cache.size
        cache.clear()
        return count
    }

    fun getCacheCount(): Int = cache.size

    suspend fun resolve(
        videoId: String,
        quality: AudioQuality = preferredQuality,
        forceRefresh: Boolean = false,
    ): Result<ResolvedAudioStream> {
        if (!isValidVideoId(videoId)) {
            val summary = StreamDiagnosticSummary(
                stage = StreamFailureStage.INVALID_VIDEO_ID,
                reason = "MALFORMED_VIDEO_ID",
            )
            val msg = summary.formatForUser("This item does not have a valid YouTube Music videoId.")
            Log.w(TAG, "Rejected invalid videoId length=${videoId.length}")
            recordTrace(
                videoId = "invalid(${videoId.length}ch)",
                quality = quality,
                success = false,
                durationMs = 0L,
                stage = StreamFailureStage.INVALID_VIDEO_ID,
                reason = "MALFORMED_VIDEO_ID",
                summaryMessage = msg,
                diagnostics = null,
            )
            return Result.failure(StreamExtractionFailureException(summary, msg))
        }

        if (forceRefresh) {
            invalidate(videoId)
        } else {
            getCached(videoId)?.let { return Result.success(it) }
        }

        val mutex = inflightLocks.computeIfAbsent(videoId) { Mutex() }
        return mutex.withLock {
            if (!forceRefresh) {
                getCached(videoId)?.let { return@withLock Result.success(it) }
            }

            val itxQuality = when (quality) {
                AudioQuality.BALANCED -> ItxAudioQuality.LOW
                AudioQuality.HIGH -> ItxAudioQuality.HIGH
                AudioQuality.LOSSLESS -> ItxAudioQuality.HIGH
            }

            // Enable all audio transports we support cleanly in Media3 ExoPlayer:
            // direct progressive, bounded byte-range, HLS (HlsMediaSource), and SABR (SabrAudioStream).
            val hints = ContentHints(wantVideo = false).withStreamCapabilities(
                allowHls = true,
                allowSabr = true,
                allowBoundedRange = true,
                allowProgressive = true,
                allowWebmVideo = false,
            )

            val startedAt = System.currentTimeMillis()
            val initSnap = initStatusProvider()
            val sessSnap = sessionStatusProvider()
            emitDiagnosticLog(
                level = "INFO",
                tag = "ResolveStart",
                videoId = videoId,
                message = "Extracting quality=$quality | cipher=${initSnap.cipherSummary()} | " +
                    "config=${initSnap.playerConfigSummary()} | ${sessSnap.toSummaryString()} | " +
                    "poToken=${initSnap.tokenProviderStatus}",
            )

            try {
                val extracted = extractor.extract(
                    videoId = videoId,
                    hints = hints,
                    audioQuality = itxQuality,
                ) ?: run {
                    val elapsedMs = System.currentTimeMillis() - startedAt
                    onConfigRefreshed?.invoke()
                    val summary = StreamDiagnosticSummary(
                        stage = StreamFailureStage.PLAYER_EXTRACTION,
                        reason = "NULL_EXTRACTED_STREAM",
                        errorCategory = StreamErrorCategory.AUDIO_FORMAT_UNAVAILABLE,
                    )
                    val msg = summary.formatForUser("InnerTubeX returned no playable stream for this song.")
                    _lastResolutionHealth.value = SubsystemHealthStatus.FAILED
                    recordTrace(
                        videoId = videoId,
                        quality = quality,
                        success = false,
                        durationMs = elapsedMs,
                        stage = StreamFailureStage.PLAYER_EXTRACTION,
                        errorCategory = StreamErrorCategory.AUDIO_FORMAT_UNAVAILABLE,
                        reason = "NULL_EXTRACTED_STREAM",
                        summaryMessage = msg,
                        diagnostics = null,
                    )
                    return@withLock Result.failure(
                        StreamExtractionFailureException(summary, msg),
                    )
                }

                onConfigRefreshed?.invoke()
                val elapsedMs = System.currentTimeMillis() - startedAt
                val resolved = extracted.toResolvedStream(videoId)
                    ?: run {
                        val summary = buildDiagnosticsSummary(
                            stage = StreamFailureStage.TRANSPORT_UNSUPPORTED,
                            errorCategory = StreamErrorCategory.AUDIO_FORMAT_UNAVAILABLE,
                            reason = "NO_COMPATIBLE_TRANSPORT",
                            diagnostics = extracted.streamDiagnostics,
                        )
                        val msg = summary.formatForUser("Extracted format has no compatible ExoPlayer URL or SABR bootstrap.")
                        _lastResolutionHealth.value = SubsystemHealthStatus.FAILED
                        recordTrace(
                            videoId = videoId,
                            quality = quality,
                            success = false,
                            durationMs = elapsedMs,
                            stage = StreamFailureStage.TRANSPORT_UNSUPPORTED,
                            errorCategory = StreamErrorCategory.AUDIO_FORMAT_UNAVAILABLE,
                            reason = "NO_COMPATIBLE_TRANSPORT",
                            summaryMessage = msg,
                            diagnostics = extracted.streamDiagnostics,
                        )
                        return@withLock Result.failure(
                            StreamExtractionFailureException(summary, msg),
                        )
                    }

                cache[videoId] = resolved
                _lastResolutionHealth.value = SubsystemHealthStatus.READY
                val okMsg = "Resolved transport=${resolved.transport} client=${resolved.clientName} " +
                    "profile=${resolved.profileId} itag=${resolved.itag} mime=${resolved.mimeType}"
                Log.i(
                    TAG,
                    "$okMsg videoId=$videoId boundedRange=${resolved.requireBoundedRange} rangeChunks=${resolved.useRangeChunks}",
                )
                recordTrace(
                    videoId = videoId,
                    quality = quality,
                    success = true,
                    durationMs = elapsedMs,
                    stage = null,
                    errorCategory = null,
                    reason = "OK",
                    summaryMessage = okMsg,
                    diagnostics = extracted.streamDiagnostics,
                    transport = resolved.transport,
                    winningClient = resolved.clientName,
                    winningProfile = resolved.profileId,
                    winningItag = resolved.itag,
                )
                Result.success(resolved)
            } catch (e: StreamResolveException) {
                onConfigRefreshed?.invoke()
                val primaryAttempts = e.diagnostics?.attempts.orEmpty()
                val primaryOutcomes = primaryAttempts.map { it.outcome }
                val primaryStage = classifyFailureStage(
                    reason = e.reason,
                    attemptOutcomes = primaryOutcomes,
                    message = e.message,
                )
                val initSnapNow = initStatusProvider()
                val primaryCategory = classifyErrorCategory(
                    reason = e.reason,
                    attemptOutcomes = primaryOutcomes,
                    message = e.message,
                    tokenProviderConfigured = initSnapNow.tokenProviderConfigured,
                    poTokenTelemetry = initSnapNow.poTokenTelemetry,
                )

                // Pass 2: Legitimate manual-only TVHTML5_SAMSUNG anonymous fallback when fast
                // automatic clients fail with auth/unplayable/format/client errors.
                val guard = tvSamsungFallbackGuard
                val canTrySamsung = guard != null &&
                    shouldTryTvSamsungFallback(primaryCategory, e.reason) &&
                    guard.shouldAttempt(videoId)

                var finalException = e
                var finalStage = primaryStage
                var finalCategory = primaryCategory
                val mergedAttemptRecords = mutableListOf<ClientAttemptRecord>()
                mergedAttemptRecords.addAll(buildAttemptRecords(primaryAttempts, initSnap, sessSnap, videoId, false, null))

                if (canTrySamsung) {
                    emitDiagnosticLog(
                        level = "INFO",
                        tag = "FallbackPass2",
                        videoId = videoId,
                        message = "Pass 1 failed ($primaryCategory/${e.reason.name}); attempting guarded ${TvSamsungFallbackGuard.CLIENT_ID} direct-audio fallback.",
                    )
                    try {
                        val fallbackExtracted = extractor.extract(
                            videoId = videoId,
                            hints = hints.copy(playbackClientOverrideId = TvSamsungFallbackGuard.CLIENT_ID),
                            audioQuality = itxQuality,
                        )
                        val fallbackResolved = fallbackExtracted?.toResolvedStream(videoId)
                        if (fallbackResolved != null) {
                            guard.recordSuccess()
                            cache[videoId] = fallbackResolved
                            _lastResolutionHealth.value = SubsystemHealthStatus.READY
                            val elapsedMs = System.currentTimeMillis() - startedAt
                            val fbRecords = buildAttemptRecords(
                                fallbackExtracted.streamDiagnostics?.attempts.orEmpty(),
                                initStatusProvider(),
                                sessionStatusProvider(),
                                videoId,
                                true,
                                fallbackResolved.clientName,
                            )
                            mergedAttemptRecords.addAll(fbRecords)
                            val okMsg = "Resolved via fallback transport=${fallbackResolved.transport} " +
                                "client=${fallbackResolved.clientName} profile=${fallbackResolved.profileId} " +
                                "itag=${fallbackResolved.itag} mime=${fallbackResolved.mimeType}"
                            Log.i(TAG, "$okMsg videoId=$videoId")
                            recordTrace(
                                videoId = videoId,
                                quality = quality,
                                success = true,
                                durationMs = elapsedMs,
                                stage = null,
                                errorCategory = null,
                                reason = "OK_FALLBACK_TV_SAMSUNG",
                                summaryMessage = okMsg,
                                diagnostics = fallbackExtracted.streamDiagnostics,
                                overrideAttempts = mergedAttemptRecords,
                                transport = fallbackResolved.transport,
                                winningClient = fallbackResolved.clientName,
                                winningProfile = fallbackResolved.profileId,
                                winningItag = fallbackResolved.itag,
                            )
                            return@withLock Result.success(fallbackResolved)
                        } else {
                            guard.recordFailure(videoId)
                            mergedAttemptRecords.add(
                                ClientAttemptRecord(
                                    clientName = TvSamsungFallbackGuard.CLIENT_ID,
                                    profileId = "manual_fallback",
                                    executed = true,
                                    outcome = if (fallbackExtracted == null) "NO_STREAM" else "NO_COMPATIBLE_TRANSPORT",
                                ),
                            )
                        }
                    } catch (fbErr: StreamResolveException) {
                        guard.recordFailure(videoId)
                        val fbAttempts = fbErr.diagnostics?.attempts.orEmpty()
                        mergedAttemptRecords.addAll(
                            buildAttemptRecords(fbAttempts, initStatusProvider(), sessionStatusProvider(), videoId, false, null),
                        )
                        if (fbAttempts.isEmpty()) {
                            mergedAttemptRecords.add(
                                ClientAttemptRecord(
                                    clientName = TvSamsungFallbackGuard.CLIENT_ID,
                                    profileId = "manual_fallback",
                                    executed = true,
                                    outcome = InnerTubeLogSanitizer.sanitize("${fbErr.reason.name}: ${fbErr.message.orEmpty()}", maxLength = 240),
                                ),
                            )
                        }
                        emitDiagnosticLog(
                            level = "WARN",
                            tag = "FallbackPass2",
                            videoId = videoId,
                            message = "${TvSamsungFallbackGuard.CLIENT_ID} fallback failed: ${fbErr.reason.name}",
                        )
                        finalException = fbErr
                        val combinedOutcomes = mergedAttemptRecords.map { it.outcome }
                        finalStage = classifyFailureStage(
                            reason = primaryExceptionReason(e, fbErr),
                            attemptOutcomes = combinedOutcomes,
                            message = e.message,
                        )
                        val fbInitNow = initStatusProvider()
                        finalCategory = classifyErrorCategory(
                            reason = primaryExceptionReason(e, fbErr),
                            attemptOutcomes = combinedOutcomes,
                            message = e.message,
                            tokenProviderConfigured = fbInitNow.tokenProviderConfigured,
                            poTokenTelemetry = fbInitNow.poTokenTelemetry,
                        )
                    } catch (fbOther: Exception) {
                        guard.recordFailure(videoId)
                        val safeFb = InnerTubeLogSanitizer.sanitize(fbOther.message).ifBlank { fbOther::class.simpleName ?: "ERROR" }
                        mergedAttemptRecords.add(
                            ClientAttemptRecord(
                                clientName = TvSamsungFallbackGuard.CLIENT_ID,
                                profileId = "manual_fallback",
                                executed = true,
                                outcome = safeFb,
                            ),
                        )
                        emitDiagnosticLog(
                            level = "WARN",
                            tag = "FallbackPass2",
                            videoId = videoId,
                            message = "${TvSamsungFallbackGuard.CLIENT_ID} fallback error: $safeFb",
                        )
                    }
                }

                val elapsedMs = System.currentTimeMillis() - startedAt
                val initSnapshot = initStatusProvider().toSanitizedSummary()
                val attemptStrings = orderAttemptStrings(mergedAttemptRecords)
                val summary = StreamDiagnosticSummary(
                    stage = finalStage,
                    reason = e.reason.name,
                    attempts = attemptStrings,
                    usedAuthenticatedWatchPage = e.diagnostics?.usedAuthenticatedWatchPage == true ||
                        finalException.diagnostics?.usedAuthenticatedWatchPage == true,
                    initStatusSummary = initSnapshot,
                    errorCategory = finalCategory,
                )
                val userMsg = summary.formatForUser(e.toUserMessage(finalStage, finalCategory))
                _lastResolutionHealth.value = if (finalCategory == StreamErrorCategory.AUTHENTICATION_REQUIRED) {
                    SubsystemHealthStatus.AUTHENTICATION_REQUIRED
                } else {
                    SubsystemHealthStatus.FAILED
                }
                Log.w(
                    TAG,
                    "StreamResolveException videoId=$videoId category=${finalCategory.name} stage=${finalStage.name} " +
                        "reason=${e.reason.name} authWatch=${summary.usedAuthenticatedWatchPage} " +
                        "init=[$initSnapshot] attempts=${summary.attempts}",
                )
                recordTrace(
                    videoId = videoId,
                    quality = quality,
                    success = false,
                    durationMs = elapsedMs,
                    stage = finalStage,
                    errorCategory = finalCategory,
                    reason = e.reason.name,
                    summaryMessage = userMsg,
                    diagnostics = e.diagnostics,
                    overrideAttempts = mergedAttemptRecords,
                )
                Result.failure(StreamExtractionFailureException(summary, userMsg, e))
            } catch (e: Exception) {
                onConfigRefreshed?.invoke()
                val elapsedMs = System.currentTimeMillis() - startedAt
                val initSnapshot = initStatusProvider().toSanitizedSummary()
                val safeDetail = InnerTubeLogSanitizer.sanitize(e.message)
                val stage = classifyThrowableStage(e, safeDetail)
                val category = classifyThrowableCategory(
                    e = e,
                    safeDetail = safeDetail,
                    tokenProviderConfigured = initStatusProvider().tokenProviderConfigured,
                )
                val summary = StreamDiagnosticSummary(
                    stage = stage,
                    reason = e::class.simpleName ?: "ERROR",
                    initStatusSummary = initSnapshot,
                    errorCategory = category,
                )
                val baseMsg = if (safeDetail.isNotBlank()) safeDetail else "Stream extraction failed."
                val userMsg = summary.formatForUser(baseMsg)
                _lastResolutionHealth.value = if (category == StreamErrorCategory.AUTHENTICATION_REQUIRED) {
                    SubsystemHealthStatus.AUTHENTICATION_REQUIRED
                } else {
                    SubsystemHealthStatus.FAILED
                }
                Log.e(TAG, "Extraction error videoId=$videoId category=${category.name} init=[$initSnapshot] $userMsg")
                recordTrace(
                    videoId = videoId,
                    quality = quality,
                    success = false,
                    durationMs = elapsedMs,
                    stage = stage,
                    errorCategory = category,
                    reason = e::class.simpleName ?: "ERROR",
                    summaryMessage = userMsg,
                    diagnostics = null,
                )
                Result.failure(StreamExtractionFailureException(summary, userMsg, e))
            }
        }
    }

    private fun emitDiagnosticLog(
        level: String,
        tag: String,
        message: String,
        videoId: String?,
    ) {
        diagnosticLogSink?.invoke(level, tag, message, videoId)
    }

    private fun primaryExceptionReason(
        primary: StreamResolveException,
        fallback: StreamResolveException,
    ): StreamResolveException.Reason = when {
        primary.reason == StreamResolveException.Reason.AGE_RESTRICTED -> primary.reason
        primary.reason == StreamResolveException.Reason.EXPLICIT_UNSUPPORTED -> primary.reason
        primary.reason == StreamResolveException.Reason.NETWORK -> primary.reason
        fallback.reason == StreamResolveException.Reason.AGE_RESTRICTED -> fallback.reason
        else -> primary.reason
    }

    private fun shouldTryTvSamsungFallback(
        category: StreamErrorCategory,
        reason: StreamResolveException.Reason,
    ): Boolean {
        if (reason == StreamResolveException.Reason.AGE_RESTRICTED ||
            reason == StreamResolveException.Reason.EXPLICIT_UNSUPPORTED ||
            reason == StreamResolveException.Reason.NETWORK
        ) {
            return false
        }
        return when (category) {
            StreamErrorCategory.AUTHENTICATION_REQUIRED,
            StreamErrorCategory.TRACK_UNPLAYABLE,
            StreamErrorCategory.AUDIO_FORMAT_UNAVAILABLE,
            StreamErrorCategory.CLIENT_UNAVAILABLE,
            -> true
            else -> false
        }
    }

    private fun buildAttemptRecords(
        rawAttempts: List<com.metrolist.innertubex.extraction.StreamAttemptDiagnostic>,
        initSnap: ExtractionInitStatus,
        sessSnap: SanitizedSessionStatus,
        videoId: String,
        success: Boolean,
        winningClient: String?,
    ): List<ClientAttemptRecord> {
        val (skipped, executed) = rawAttempts.partition {
            it.outcome.trimStart().startsWith("selection:", ignoreCase = true)
        }
        return (executed + skipped).map { attempt ->
            val outcome = InnerTubeLogSanitizer.sanitize(attempt.outcome, maxLength = 240)
            val lower = outcome.lowercase()
            val isExecuted = !attempt.outcome.trimStart().startsWith("selection:", ignoreCase = true)
            val record = ClientAttemptRecord(
                clientName = attempt.clientName,
                profileId = attempt.profileId.orEmpty().ifBlank { "default" },
                executed = isExecuted,
                outcome = outcome,
                userAgentSummary = InnerTubeLogSanitizer.sanitize(attempt.userAgent, maxLength = 100).ifBlank { null },
                cipherSignal = lower.contains("cipher") || lower.contains("quack") ||
                    lower.contains("signature") || lower.contains("n-transform") || lower.contains("player_js"),
                configSignal = lower.contains("player config") || lower.contains("watch config") ||
                    lower.contains("reload_player") || lower.contains("visitor"),
                authSignal = lower.contains("login") ||
                    lower.contains("sign in") ||
                    lower.contains("sign_in") ||
                    lower.contains("not a bot") ||
                    lower.contains("auth"),
                poTokenSignal = lower.contains("po-token") || lower.contains("po token") ||
                    lower.contains("po_token") || lower.contains("potoken") ||
                    lower.contains("gvs") || lower.contains("attestation"),
            )
            val modeLabel = if (record.executed) "EXECUTED" else "SKIPPED"
            val logLine = "client=${record.clientName} profile=${record.profileId} mode=$modeLabel " +
                "outcome=${record.outcome} | cipher=${initSnap.cipherInitialized} " +
                "config=${initSnap.playerConfigHealth().label} auth=${sessSnap.authenticated} " +
                "poToken=${initSnap.poTokenHealth().label}"
            if (record.executed) {
                Log.i(TAG, "[ClientAttempt] videoId=$videoId $logLine")
                emitDiagnosticLog(
                    level = if (success && record.clientName == winningClient) "INFO" else "WARN",
                    tag = "ClientAttempt",
                    message = logLine,
                    videoId = videoId,
                )
            } else {
                Log.d(TAG, "[ClientSkipped] videoId=$videoId $logLine")
            }
            record
        }
    }

    private fun orderAttemptStrings(records: List<ClientAttemptRecord>): List<String> {
        val (skipped, executed) = records.partition { !it.executed }
        return (executed + skipped).map { rec ->
            "${rec.clientName}(${InnerTubeLogSanitizer.sanitize(rec.outcome, maxLength = 96)})"
        }
    }

    private fun recordTrace(
        videoId: String,
        quality: AudioQuality,
        success: Boolean,
        durationMs: Long,
        stage: StreamFailureStage?,
        reason: String,
        summaryMessage: String,
        diagnostics: StreamDiagnostics?,
        errorCategory: StreamErrorCategory? = stage?.let { defaultCategoryForStage(it) },
        overrideAttempts: List<ClientAttemptRecord>? = null,
        transport: StreamTransport? = null,
        winningClient: String? = null,
        winningProfile: String? = null,
        winningItag: Int? = null,
    ) {
        val initSnap = initStatusProvider()
        val sessSnap = sessionStatusProvider()
        val authStatus = "${sessSnap.toSummaryString()}, authWatch=${diagnostics?.usedAuthenticatedWatchPage == true}"
        val cipherStatus = initSnap.cipherSummary()
        val configStatus = initSnap.playerConfigSummary()
        val poTokenStatus = initSnap.tokenProviderStatus

        val orderedAttempts = overrideAttempts ?: buildAttemptRecords(
            rawAttempts = diagnostics?.attempts.orEmpty(),
            initSnap = initSnap,
            sessSnap = sessSnap,
            videoId = videoId,
            success = success,
            winningClient = winningClient,
        )

        val trace = ExtractionTraceRecord(
            id = traceCounter.incrementAndGet(),
            timestampMs = System.currentTimeMillis(),
            videoId = videoId,
            requestedQuality = quality.name,
            success = success,
            durationMs = durationMs,
            stage = stage,
            errorCategory = errorCategory,
            reason = reason,
            summaryMessage = InnerTubeLogSanitizer.sanitize(summaryMessage, maxLength = 500),
            transport = transport,
            winningClient = winningClient,
            winningProfile = winningProfile,
            winningItag = winningItag,
            usedAuthenticatedWatchPage = diagnostics?.usedAuthenticatedWatchPage == true,
            cipherStatus = cipherStatus,
            playerConfigStatus = configStatus,
            authStatus = authStatus,
            poTokenStatus = poTokenStatus,
            clientAttempts = orderedAttempts,
        )
        _extractionHistory.update { current ->
            (listOf(trace) + current).take(MAX_TRACE_HISTORY)
        }
        emitDiagnosticLog(
            level = if (success) "INFO" else "ERROR",
            tag = if (success) "ResolveSuccess" else "ResolveFailed",
            message = "${errorCategory?.name ?: stage?.name ?: "OK"}($reason) in ${durationMs}ms | executed=${orderedAttempts.count { it.executed }} skipped=${orderedAttempts.count { !it.executed }} | $summaryMessage",
            videoId = videoId,
        )
    }

    private fun ExtractedStream.toResolvedStream(videoId: String): ResolvedAudioStream? {
        val rawUrl = audioUrl.orEmpty()
        val hasHttpUrl = rawUrl.startsWith("http://") || rawUrl.startsWith("https://")
        val sabr = sabrBootstrap
        val isHls = hasHttpUrl && (
            mimeType?.contains("mpegurl", ignoreCase = true) == true ||
                rawUrl.contains(".m3u8", ignoreCase = true) ||
                rawUrl.contains("/hls_playlist", ignoreCase = true)
            )

        val transport = when {
            sabr != null -> StreamTransport.SABR
            isHls -> StreamTransport.HLS
            hasHttpUrl && (requireBoundedRange || useRangeChunks) -> StreamTransport.BOUNDED_RANGE
            hasHttpUrl -> StreamTransport.DIRECT_PROGRESSIVE
            else -> return null
        }

        val expMs = runCatching { expiresAt?.toEpochMilliseconds() }.getOrNull()
        return ResolvedAudioStream(
            videoId = videoId,
            transport = transport,
            url = if (hasHttpUrl) rawUrl else "",
            headers = headers,
            mimeType = mimeType,
            codecs = codecs,
            bitrateBps = bitrate,
            sampleRateHz = sampleRate,
            contentLengthBytes = contentLengthBytes,
            requireBoundedRange = requireBoundedRange,
            useRangeChunks = useRangeChunks,
            rangeChunkSizeBytes = rangeChunkSizeBytes,
            sabrBootstrap = sabr,
            clientName = clientName,
            profileId = profileId,
            itag = itag,
            cachedAtMs = System.currentTimeMillis(),
            expiresAtMs = expMs,
        )
    }

    private fun buildDiagnosticsSummary(
        stage: StreamFailureStage,
        reason: String,
        diagnostics: StreamDiagnostics?,
        initStatusSummary: String? = null,
        errorCategory: StreamErrorCategory = defaultCategoryForStage(stage),
    ): StreamDiagnosticSummary {
        val rawAttempts = diagnostics?.attempts.orEmpty()
        val (skipped, executed) = rawAttempts.partition {
            it.outcome.trimStart().startsWith("selection:", ignoreCase = true)
        }
        val attempts = (executed + skipped).map { attempt ->
            val outcome = InnerTubeLogSanitizer.sanitize(attempt.outcome, maxLength = 96)
            "${attempt.clientName}($outcome)"
        }
        return StreamDiagnosticSummary(
            stage = stage,
            reason = reason,
            attempts = attempts,
            usedAuthenticatedWatchPage = diagnostics?.usedAuthenticatedWatchPage == true,
            initStatusSummary = initStatusSummary,
            errorCategory = errorCategory,
        )
    }

    private fun StreamResolveException.toUserMessage(
        stage: StreamFailureStage,
        category: StreamErrorCategory,
    ): String = when (category) {
        StreamErrorCategory.PO_TOKEN_UNAVAILABLE ->
            "No PO-token provider is configured for YouTube playback clients that require attestation."
        StreamErrorCategory.PO_TOKEN_REQUIRED ->
            "YouTube required a valid PO token / attestation for this track."
        StreamErrorCategory.BOTGUARD_INIT_FAILURE ->
            "BotGuard WebView runtime failed to initialize for PO-token attestation."
        StreamErrorCategory.BOTGUARD_RUNTIME_UNAVAILABLE ->
            "BotGuard JavaScript runtime functions were unavailable inside the WebView asset."
        StreamErrorCategory.JS_BRIDGE_UNAVAILABLE ->
            "The Android-to-WebView JavaScript bridge (AuraPoTokenBridge) was unavailable after page load."
        StreamErrorCategory.BOTGUARD_CHALLENGE_FAILURE ->
            "BotGuard attestation challenge failed to produce a valid PO token."
        StreamErrorCategory.AUTHENTICATION_REQUIRED ->
            "YouTube Music requires sign-in to play streams on this session. Sign in via Settings → YouTube Music Account."
        StreamErrorCategory.GEO_RESTRICTED ->
            "This track is geo-restricted or unavailable in your region."
        StreamErrorCategory.AGE_RESTRICTED ->
            "This track is age-restricted on YouTube Music."
        StreamErrorCategory.CIPHER_ERROR ->
            "Player cipher resolution failed for this track."
        StreamErrorCategory.CONFIGURATION_ERROR ->
            "Player configuration resolution failed for this track."
        StreamErrorCategory.NETWORK_ERROR ->
            "Network error while extracting audio stream."
        StreamErrorCategory.STREAM_EXPIRED ->
            "Stream URL expired before playback started. Please retry."
        StreamErrorCategory.AUDIO_FORMAT_UNAVAILABLE ->
            "No compatible audio format was found for this track."
        StreamErrorCategory.CLIENT_UNAVAILABLE ->
            "Available playback clients are currently unsupported or unavailable for this track."
        StreamErrorCategory.TRACK_UNPLAYABLE ->
            when (reason) {
                StreamResolveException.Reason.EXPLICIT_UNSUPPORTED ->
                    "Explicit playback is restricted for this track."
                StreamResolveException.Reason.NO_MUSIC_VIDEO ->
                    "No playable audio version was found for this item."
                else ->
                    "This track is currently unplayable on YouTube Music."
            }
        StreamErrorCategory.UNKNOWN_ERROR -> when {
            stage == StreamFailureStage.CONTENT_UNSUPPORTED ->
                "Available playback clients do not support this track's content type."
            else -> InnerTubeLogSanitizer.sanitize(message).ifBlank { "Could not extract audio stream." }
        }
    }

    companion object {
        private const val TAG = "AudioStreamResolver"
        private const val MAX_TRACE_HISTORY = 30

        const val SCHEME = "innertubex"
        const val PREFIX = "innertubex://"
        const val PREFIX_HLS = "innertubex-hls://"
        const val PREFIX_RANGE = "innertubex-range://"
        const val PREFIX_SABR = "innertubex-sabr://"

        private val VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")

        fun defaultCategoryForStage(stage: StreamFailureStage): StreamErrorCategory = when (stage) {
            StreamFailureStage.INVALID_VIDEO_ID -> StreamErrorCategory.TRACK_UNPLAYABLE
            StreamFailureStage.CONFIG_OR_CIPHER -> StreamErrorCategory.CONFIGURATION_ERROR
            StreamFailureStage.PO_TOKEN_OR_ATTESTATION -> StreamErrorCategory.PO_TOKEN_UNAVAILABLE
            StreamFailureStage.AUTH_REQUIRED -> StreamErrorCategory.AUTHENTICATION_REQUIRED
            StreamFailureStage.CONTENT_UNSUPPORTED -> StreamErrorCategory.CLIENT_UNAVAILABLE
            StreamFailureStage.PLAYER_EXTRACTION -> StreamErrorCategory.TRACK_UNPLAYABLE
            StreamFailureStage.TRANSPORT_UNSUPPORTED -> StreamErrorCategory.AUDIO_FORMAT_UNAVAILABLE
            StreamFailureStage.STREAM_OPEN -> StreamErrorCategory.STREAM_EXPIRED
            StreamFailureStage.NETWORK -> StreamErrorCategory.NETWORK_ERROR
        }

        fun classifyErrorCategory(
            reason: StreamResolveException.Reason,
            attemptOutcomes: List<String>,
            message: String?,
            tokenProviderConfigured: Boolean = false,
            poTokenTelemetry: com.example.data.remote.potoken.PoTokenProviderTelemetry? = null,
        ): StreamErrorCategory {
            if (reason == StreamResolveException.Reason.NETWORK) {
                return StreamErrorCategory.NETWORK_ERROR
            }
            if (reason == StreamResolveException.Reason.AGE_RESTRICTED) {
                return StreamErrorCategory.AGE_RESTRICTED
            }

            val trimmed = attemptOutcomes.map { it.trim().lowercase() }
            val (selectionOutcomes, executedOutcomes) = trimmed.partition {
                it.startsWith("selection:")
            }
            val msg = message.orEmpty().lowercase()
            val allText = (executedOutcomes + selectionOutcomes + msg).joinToString(" | ")
            val executedText = executedOutcomes.joinToString(" | ")

            fun String.isGeoSignal(): Boolean =
                contains("country") || contains("region") || contains("geo") ||
                    contains("not available in your") || contains("unavailable in your")
            fun String.isAgeSignal(): Boolean =
                contains("age-restricted") || contains("age restricted") || contains("confirm your age") ||
                    contains("age_check") || contains("inappropriate for some users")
            fun String.isExpiredSignal(): Boolean =
                contains("expired") || contains("http 410") || contains("410 gone") || contains("reload_player")
            // Match genuine cipher/deobfuscation failures only — never InnerTubeX diagnostic
            // metadata like "cipherOnly", "adaptive_cipher=0", or "progressive_cipher=0".
            fun String.isCipherSignal(): Boolean =
                contains("quackjs") || contains("quack") ||
                    contains("signature transform") || contains("n-transform") ||
                    contains("cipher compilation") || contains("cipher failed") ||
                    contains("cipher error") || contains("cipher failure") ||
                    contains("decipher failed") || contains("player_js failed") ||
                    contains("player_js error")
            fun String.isConfigSignal(): Boolean =
                contains("player config") || contains("watch config") || contains("missing config") ||
                    contains("faraday")
            fun String.isBotGuardInitSignal(): Boolean =
                contains("botguard_init") || contains("botguard init") || contains("botguard vm") ||
                    contains("webview unavailable") || contains("webview_crash") || contains("webview crashed") ||
                    contains("po_token.html") || contains("render process gone")
            fun String.isBotGuardChallengeSignal(): Boolean =
                contains("botguard_challenge") || contains("botguard challenge") ||
                    contains("generateit") || contains("att/get") ||
                    contains("integrity response") || contains("integrity token") ||
                    contains("untrusted or invalid botguard") || contains("botguard snapshot")
            fun String.isPoTokenSignal(): Boolean =
                contains("po-token") || contains("po token") || contains("po_token") ||
                    contains("potoken") || contains("tokenunavailable") ||
                    contains("gvs") || contains("attestation") || contains("botguard")
            fun String.isAuthSignal(): Boolean =
                contains("login") || contains("sign in") || contains("sign_in") || contains("not a bot")
            fun String.isFormatSignal(): Boolean =
                contains("no_music_video") || contains("no playable audio") ||
                    contains("no compatible") || contains("no_format") || contains("no format")
            fun String.isContentUnsupportedSignal(): Boolean =
                contains("content type unsupported")

            fun telemetryFallbackCategory(): StreamErrorCategory? = when {
                poTokenTelemetry?.lastErrorKind == com.example.data.remote.potoken.PoTokenErrorKind.JS_BRIDGE_UNAVAILABLE ->
                    StreamErrorCategory.JS_BRIDGE_UNAVAILABLE
                poTokenTelemetry?.lastErrorKind == com.example.data.remote.potoken.PoTokenErrorKind.BOTGUARD_RUNTIME_UNAVAILABLE ->
                    StreamErrorCategory.BOTGUARD_RUNTIME_UNAVAILABLE
                poTokenTelemetry?.runtimeStatus == com.example.data.remote.potoken.BotGuardRuntimeStatus.INIT_FAILED ||
                    poTokenTelemetry?.runtimeStatus == com.example.data.remote.potoken.BotGuardRuntimeStatus.WEBVIEW_ERROR ->
                    StreamErrorCategory.BOTGUARD_INIT_FAILURE
                poTokenTelemetry?.runtimeStatus == com.example.data.remote.potoken.BotGuardRuntimeStatus.CHALLENGE_FAILED ->
                    StreamErrorCategory.BOTGUARD_CHALLENGE_FAILURE
                poTokenTelemetry?.runtimeStatus == com.example.data.remote.potoken.BotGuardRuntimeStatus.SERVICE_UNAVAILABLE ||
                    poTokenTelemetry?.runtimeStatus == com.example.data.remote.potoken.BotGuardRuntimeStatus.COOLDOWN ->
                    StreamErrorCategory.PO_TOKEN_UNAVAILABLE
                else -> null
            }

            val focus = if (executedOutcomes.isNotEmpty()) executedText else allText

            return when {
                focus.isAgeSignal() -> StreamErrorCategory.AGE_RESTRICTED
                focus.isGeoSignal() -> StreamErrorCategory.GEO_RESTRICTED
                focus.isExpiredSignal() -> StreamErrorCategory.STREAM_EXPIRED
                focus.isBotGuardInitSignal() -> StreamErrorCategory.BOTGUARD_INIT_FAILURE
                focus.isBotGuardChallengeSignal() -> StreamErrorCategory.BOTGUARD_CHALLENGE_FAILURE
                executedOutcomes.isNotEmpty() -> {
                    val pureAuth = executedOutcomes.count { it.isAuthSignal() && !it.isPoTokenSignal() }
                    val poCount = executedOutcomes.count { it.isPoTokenSignal() }
                    val authCount = executedOutcomes.count { it.isAuthSignal() }
                    val cipherCount = executedOutcomes.count { it.isCipherSignal() }
                    val configCount = executedOutcomes.count { it.isConfigSignal() }
                    val unsupportedCount = executedOutcomes.count { it.isContentUnsupportedSignal() }
                    val formatCount = executedOutcomes.count { it.isFormatSignal() }
                    when {
                        cipherCount > 0 && cipherCount > pureAuth && cipherCount > poCount ->
                            StreamErrorCategory.CIPHER_ERROR
                        configCount > 0 && configCount > pureAuth && configCount > poCount ->
                            StreamErrorCategory.CONFIGURATION_ERROR
                        pureAuth > 0 && pureAuth >= poCount ->
                            StreamErrorCategory.AUTHENTICATION_REQUIRED
                        poCount > 0 ->
                            telemetryFallbackCategory()
                                ?: if (tokenProviderConfigured) StreamErrorCategory.PO_TOKEN_REQUIRED else StreamErrorCategory.PO_TOKEN_UNAVAILABLE
                        authCount > 0 ->
                            StreamErrorCategory.AUTHENTICATION_REQUIRED
                        formatCount > 0 || reason == StreamResolveException.Reason.NO_MUSIC_VIDEO ->
                            StreamErrorCategory.AUDIO_FORMAT_UNAVAILABLE
                        unsupportedCount > 0 || reason == StreamResolveException.Reason.EXPLICIT_UNSUPPORTED ->
                            StreamErrorCategory.CLIENT_UNAVAILABLE
                        reason == StreamResolveException.Reason.UNAVAILABLE ->
                            telemetryFallbackCategory() ?: StreamErrorCategory.TRACK_UNPLAYABLE
                        reason == StreamResolveException.Reason.NO_PLAYABLE_STREAM ->
                            telemetryFallbackCategory() ?: StreamErrorCategory.AUDIO_FORMAT_UNAVAILABLE
                        else -> StreamErrorCategory.UNKNOWN_ERROR
                    }
                }
                focus.isCipherSignal() -> StreamErrorCategory.CIPHER_ERROR
                focus.isConfigSignal() -> StreamErrorCategory.CONFIGURATION_ERROR
                selectionOutcomes.isNotEmpty() -> {
                    when {
                        allText.isPoTokenSignal() ->
                            telemetryFallbackCategory()
                                ?: if (tokenProviderConfigured) StreamErrorCategory.PO_TOKEN_REQUIRED else StreamErrorCategory.PO_TOKEN_UNAVAILABLE
                        allText.isAuthSignal() -> StreamErrorCategory.AUTHENTICATION_REQUIRED
                        allText.isContentUnsupportedSignal() -> StreamErrorCategory.CLIENT_UNAVAILABLE
                        else -> telemetryFallbackCategory() ?: StreamErrorCategory.CLIENT_UNAVAILABLE
                    }
                }
                reason == StreamResolveException.Reason.NO_MUSIC_VIDEO ->
                    StreamErrorCategory.AUDIO_FORMAT_UNAVAILABLE
                reason == StreamResolveException.Reason.UNAVAILABLE ->
                    telemetryFallbackCategory() ?: StreamErrorCategory.TRACK_UNPLAYABLE
                reason == StreamResolveException.Reason.NO_PLAYABLE_STREAM ->
                    telemetryFallbackCategory() ?: StreamErrorCategory.AUDIO_FORMAT_UNAVAILABLE
                msg.isAuthSignal() -> StreamErrorCategory.AUTHENTICATION_REQUIRED
                msg.isPoTokenSignal() ->
                    telemetryFallbackCategory()
                        ?: if (tokenProviderConfigured) StreamErrorCategory.PO_TOKEN_REQUIRED else StreamErrorCategory.PO_TOKEN_UNAVAILABLE
                else -> StreamErrorCategory.UNKNOWN_ERROR
            }
        }

        fun classifyThrowableCategory(
            e: Throwable,
            safeDetail: String,
            tokenProviderConfigured: Boolean = false,
        ): StreamErrorCategory {
            val lower = safeDetail.lowercase()
            return when {
                e is com.example.data.remote.potoken.BotGuardInitException -> when (e.errorKind) {
                    com.example.data.remote.potoken.PoTokenErrorKind.JS_BRIDGE_UNAVAILABLE ->
                        StreamErrorCategory.JS_BRIDGE_UNAVAILABLE
                    com.example.data.remote.potoken.PoTokenErrorKind.BOTGUARD_RUNTIME_UNAVAILABLE ->
                        StreamErrorCategory.BOTGUARD_RUNTIME_UNAVAILABLE
                    else -> StreamErrorCategory.BOTGUARD_INIT_FAILURE
                }
                e is com.example.data.remote.potoken.BotGuardChallengeException ->
                    StreamErrorCategory.BOTGUARD_CHALLENGE_FAILURE
                e is com.example.data.remote.potoken.PoTokenServiceException -> when (e.kind) {
                    com.example.data.remote.potoken.PoTokenErrorKind.JS_BRIDGE_UNAVAILABLE ->
                        StreamErrorCategory.JS_BRIDGE_UNAVAILABLE
                    com.example.data.remote.potoken.PoTokenErrorKind.BOTGUARD_RUNTIME_UNAVAILABLE ->
                        StreamErrorCategory.BOTGUARD_RUNTIME_UNAVAILABLE
                    com.example.data.remote.potoken.PoTokenErrorKind.BOTGUARD_INIT,
                    com.example.data.remote.potoken.PoTokenErrorKind.WEBVIEW_CRASH,
                    -> StreamErrorCategory.BOTGUARD_INIT_FAILURE
                    com.example.data.remote.potoken.PoTokenErrorKind.BOTGUARD_CHALLENGE ->
                        StreamErrorCategory.BOTGUARD_CHALLENGE_FAILURE
                    com.example.data.remote.potoken.PoTokenErrorKind.NETWORK ->
                        StreamErrorCategory.NETWORK_ERROR
                    com.example.data.remote.potoken.PoTokenErrorKind.TIMEOUT -> when (e.stage) {
                        com.example.data.remote.potoken.PoTokenStage.WEBVIEW_CREATE,
                        com.example.data.remote.potoken.PoTokenStage.WEBVIEW_CREATED,
                        com.example.data.remote.potoken.PoTokenStage.BRIDGE_REGISTERED,
                        com.example.data.remote.potoken.PoTokenStage.HTML_LOAD_STARTED,
                        com.example.data.remote.potoken.PoTokenStage.HTML_PAGE_FINISHED,
                        com.example.data.remote.potoken.PoTokenStage.WEBVIEW_LOAD,
                        com.example.data.remote.potoken.PoTokenStage.BOTGUARD_VM_INIT,
                        -> StreamErrorCategory.BOTGUARD_INIT_FAILURE
                        com.example.data.remote.potoken.PoTokenStage.BRIDGE_PING_SUCCESS ->
                            StreamErrorCategory.JS_BRIDGE_UNAVAILABLE
                        com.example.data.remote.potoken.PoTokenStage.JS_RUNTIME_READY ->
                            StreamErrorCategory.BOTGUARD_RUNTIME_UNAVAILABLE
                        com.example.data.remote.potoken.PoTokenStage.BOTGUARD_SNAPSHOT,
                        com.example.data.remote.potoken.PoTokenStage.BOTGUARD_SNAPSHOT_READY,
                        com.example.data.remote.potoken.PoTokenStage.GENERATE_IT,
                        com.example.data.remote.potoken.PoTokenStage.GENERATE_IT_SUCCESS,
                        com.example.data.remote.potoken.PoTokenStage.INTEGRITY_TOKEN_READY,
                        com.example.data.remote.potoken.PoTokenStage.MINTER_INIT,
                        com.example.data.remote.potoken.PoTokenStage.PO_TOKEN_MINTER_READY,
                        com.example.data.remote.potoken.PoTokenStage.TOKEN_MINT_PLAYER,
                        com.example.data.remote.potoken.PoTokenStage.TOKEN_MINT_STREAM,
                        -> StreamErrorCategory.BOTGUARD_CHALLENGE_FAILURE
                        else -> StreamErrorCategory.PO_TOKEN_UNAVAILABLE
                    }
                    else -> StreamErrorCategory.PO_TOKEN_UNAVAILABLE
                }
                lower.contains("js bridge") || lower.contains("js_bridge_unavailable") || lower.contains("aurapotokenbridge") ->
                    StreamErrorCategory.JS_BRIDGE_UNAVAILABLE
                lower.contains("botguard_runtime_unavailable") || lower.contains("botguard js runtime unavailable") ->
                    StreamErrorCategory.BOTGUARD_RUNTIME_UNAVAILABLE
                lower.contains("botguard_init") || lower.contains("botguard init") || lower.contains("botguard vm") ||
                    lower.contains("webview unavailable") || lower.contains("webview_crash") ||
                    lower.contains("po_token.html") || lower.contains("render process gone") ->
                    StreamErrorCategory.BOTGUARD_INIT_FAILURE
                lower.contains("botguard_challenge") || lower.contains("botguard challenge") ||
                    lower.contains("generateit") || lower.contains("att/get") ||
                    lower.contains("integrity response") || lower.contains("integrity token") ||
                    lower.contains("untrusted or invalid botguard") || lower.contains("botguard snapshot") ->
                    StreamErrorCategory.BOTGUARD_CHALLENGE_FAILURE
                lower.contains("potokenservice") || lower.contains("po-token") || lower.contains("po token") ||
                    lower.contains("po_token") || lower.contains("potoken") || lower.contains("attestation") ||
                    lower.contains("botguard") ->
                    StreamErrorCategory.PO_TOKEN_UNAVAILABLE
                e is java.io.IOException || lower.contains("timeout") || lower.contains("resolve host") ->
                    StreamErrorCategory.NETWORK_ERROR
                lower.contains("410") || lower.contains("expired") || lower.contains("reload_player") ->
                    StreamErrorCategory.STREAM_EXPIRED
                lower.contains("quack") || lower.contains("signature transform") || lower.contains("n-transform") ||
                    lower.contains("cipher compilation") || lower.contains("cipher failed") || lower.contains("cipher error") ->
                    StreamErrorCategory.CIPHER_ERROR
                lower.contains("player config") || lower.contains("watch config") || lower.contains("faraday") ->
                    StreamErrorCategory.CONFIGURATION_ERROR
                lower.contains("login") || lower.contains("sign in") || lower.contains("sign_in") || lower.contains("not a bot") ->
                    StreamErrorCategory.AUTHENTICATION_REQUIRED
                lower.contains("content type unsupported") ->
                    StreamErrorCategory.CLIENT_UNAVAILABLE
                lower.contains("age-restricted") || lower.contains("age restricted") ->
                    StreamErrorCategory.AGE_RESTRICTED
                lower.contains("country") || lower.contains("region") || lower.contains("geo") ->
                    StreamErrorCategory.GEO_RESTRICTED
                else -> StreamErrorCategory.UNKNOWN_ERROR
            }
        }

        fun classifyFailureStage(
            reason: StreamResolveException.Reason,
            attemptOutcomes: List<String>,
            message: String?,
        ): StreamFailureStage {
            if (reason == StreamResolveException.Reason.NETWORK) {
                return StreamFailureStage.NETWORK
            }
            val trimmed = attemptOutcomes.map { it.trim().lowercase() }
            val (selectionOutcomes, executedOutcomes) = trimmed.partition {
                it.startsWith("selection:")
            }
            val msg = message.orEmpty().lowercase()

            fun String.isPoTokenSignal(): Boolean =
                contains("po-token") ||
                    contains("po token") ||
                    contains("po_token") ||
                    contains("potoken") ||
                    contains("tokenunavailable") ||
                    contains("gvs") ||
                    contains("attestation") ||
                    contains("botguard")

            fun String.isCipherSignal(): Boolean =
                contains("quackjs") ||
                    contains("quack") ||
                    contains("player config") ||
                    contains("signature transform") ||
                    contains("n-transform") ||
                    contains("cipher compilation") ||
                    contains("cipher failed") ||
                    contains("cipher error") ||
                    contains("cipher failure") ||
                    contains("decipher failed") ||
                    contains("reload_player")

            fun String.isAuthSignal(): Boolean =
                contains("login") ||
                    contains("sign in") ||
                    contains("sign_in") ||
                    contains("not a bot")

            fun String.isContentUnsupportedSignal(): Boolean =
                contains("content type unsupported")

            // When at least one eligible client actually executed a request, classify from those
            // executed outcomes first so pre-flight `selection:` skips never mask the real error.
            if (executedOutcomes.isNotEmpty()) {
                val poTokenCount = executedOutcomes.count { it.isPoTokenSignal() }
                val cipherCount = executedOutcomes.count { it.isCipherSignal() }
                val authCount = executedOutcomes.count { it.isAuthSignal() }
                val pureAuthCount = executedOutcomes.count { it.isAuthSignal() && !it.isPoTokenSignal() }
                val contentCount = executedOutcomes.count { it.isContentUnsupportedSignal() }
                return when {
                    cipherCount > 0 && cipherCount > poTokenCount && cipherCount > pureAuthCount ->
                        StreamFailureStage.CONFIG_OR_CIPHER
                    pureAuthCount > 0 && pureAuthCount >= poTokenCount && pureAuthCount >= contentCount ->
                        StreamFailureStage.AUTH_REQUIRED
                    poTokenCount > 0 ->
                        StreamFailureStage.PO_TOKEN_OR_ATTESTATION
                    authCount > 0 && authCount >= contentCount ->
                        StreamFailureStage.AUTH_REQUIRED
                    contentCount > 0 ->
                        StreamFailureStage.CONTENT_UNSUPPORTED
                    msg.isCipherSignal() ->
                        StreamFailureStage.CONFIG_OR_CIPHER
                    msg.isPoTokenSignal() ->
                        StreamFailureStage.PO_TOKEN_OR_ATTESTATION
                    msg.isAuthSignal() ->
                        StreamFailureStage.AUTH_REQUIRED
                    msg.isContentUnsupportedSignal() ->
                        StreamFailureStage.CONTENT_UNSUPPORTED
                    else -> StreamFailureStage.PLAYER_EXTRACTION
                }
            }

            // No client actually executed — classify from pre-flight selection rejections & message.
            val poTokenCount = selectionOutcomes.count { it.isPoTokenSignal() }
            val cipherCount = selectionOutcomes.count { it.isCipherSignal() }
            val authCount = selectionOutcomes.count { it.isAuthSignal() }
            val contentCount = selectionOutcomes.count { it.isContentUnsupportedSignal() }

            return when {
                poTokenCount > 0 && poTokenCount >= cipherCount ->
                    StreamFailureStage.PO_TOKEN_OR_ATTESTATION
                cipherCount > 0 ->
                    StreamFailureStage.CONFIG_OR_CIPHER
                msg.isPoTokenSignal() ->
                    StreamFailureStage.PO_TOKEN_OR_ATTESTATION
                msg.isCipherSignal() ->
                    StreamFailureStage.CONFIG_OR_CIPHER
                authCount > 0 && authCount >= contentCount ->
                    StreamFailureStage.AUTH_REQUIRED
                contentCount > 0 ->
                    StreamFailureStage.CONTENT_UNSUPPORTED
                msg.isAuthSignal() ->
                    StreamFailureStage.AUTH_REQUIRED
                msg.isContentUnsupportedSignal() ->
                    StreamFailureStage.CONTENT_UNSUPPORTED
                else -> StreamFailureStage.PLAYER_EXTRACTION
            }
        }

        fun classifyThrowableStage(e: Throwable, safeDetail: String): StreamFailureStage {
            val lower = safeDetail.lowercase()
            return when {
                e is com.example.data.remote.potoken.BotGuardInitException ||
                    e is com.example.data.remote.potoken.BotGuardChallengeException ||
                    e is com.example.data.remote.potoken.PoTokenServiceException ->
                    if (e is com.example.data.remote.potoken.PoTokenServiceException &&
                        e.kind == com.example.data.remote.potoken.PoTokenErrorKind.NETWORK
                    ) {
                        StreamFailureStage.NETWORK
                    } else {
                        StreamFailureStage.PO_TOKEN_OR_ATTESTATION
                    }
                e is java.io.IOException || lower.contains("timeout") || lower.contains("resolve host") ->
                    StreamFailureStage.NETWORK
                lower.contains("po-token") ||
                    lower.contains("po token") ||
                    lower.contains("po_token") ||
                    lower.contains("potoken") ||
                    lower.contains("attestation") ||
                    lower.contains("botguard") ||
                    lower.contains("generateit") ||
                    lower.contains("att/get") ||
                    lower.contains("po_token.html") ->
                    StreamFailureStage.PO_TOKEN_OR_ATTESTATION
                lower.contains("cipher") ||
                    lower.contains("quack") ||
                    lower.contains("player config") ||
                    lower.contains("signature transform") ||
                    lower.contains("n-transform") ->
                    StreamFailureStage.CONFIG_OR_CIPHER
                lower.contains("login") ||
                    lower.contains("sign in") ||
                    lower.contains("sign_in") ||
                    lower.contains("not a bot") ->
                    StreamFailureStage.AUTH_REQUIRED
                lower.contains("content type unsupported") ->
                    StreamFailureStage.CONTENT_UNSUPPORTED
                else -> StreamFailureStage.PLAYER_EXTRACTION
            }
        }

        fun isValidVideoId(videoId: String): Boolean = VIDEO_ID_REGEX.matches(videoId)

        fun buildUri(videoId: String): String = "$PREFIX$videoId"

        fun buildTransportUri(videoId: String, transport: StreamTransport): String = when (transport) {
            StreamTransport.HLS -> "$PREFIX_HLS$videoId"
            StreamTransport.BOUNDED_RANGE -> "$PREFIX_RANGE$videoId"
            StreamTransport.SABR -> "$PREFIX_SABR$videoId"
            StreamTransport.DIRECT_PROGRESSIVE -> "$PREFIX$videoId"
        }

        fun extractVideoId(uri: String): String? = when {
            uri.startsWith(PREFIX_HLS) -> uri.removePrefix(PREFIX_HLS).takeIf { it.isNotBlank() }
            uri.startsWith(PREFIX_RANGE) -> uri.removePrefix(PREFIX_RANGE).takeIf { it.isNotBlank() }
            uri.startsWith(PREFIX_SABR) -> uri.removePrefix(PREFIX_SABR).takeIf { it.isNotBlank() }
            uri.startsWith(PREFIX) -> uri.removePrefix(PREFIX).takeIf { it.isNotBlank() }
            else -> null
        }

        fun isInnerTubeXUri(uri: String): Boolean = extractVideoId(uri) != null
    }
}
