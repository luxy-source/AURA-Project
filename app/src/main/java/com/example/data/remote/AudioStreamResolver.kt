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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

enum class StreamTransport(val badge: String) {
    DIRECT_PROGRESSIVE("DIRECT"),
    BOUNDED_RANGE("RANGE"),
    HLS("HLS"),
    SABR("SABR"),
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
) {
    fun formatForUser(baseMessage: String): String {
        val attemptsPart = if (attempts.isNotEmpty()) {
            val shown = attempts.take(MAX_DISPLAYED_ATTEMPTS).joinToString(", ")
            val hidden = attempts.size - MAX_DISPLAYED_ATTEMPTS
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
) {
    private val cache = ConcurrentHashMap<String, ResolvedAudioStream>()
    private val inflightLocks = ConcurrentHashMap<String, Mutex>()

    @Volatile
    private var preferredQuality: AudioQuality = AudioQuality.HIGH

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

            try {
                val extracted = extractor.extract(
                    videoId = videoId,
                    hints = hints,
                    audioQuality = itxQuality,
                ) ?: run {
                    val summary = StreamDiagnosticSummary(
                        stage = StreamFailureStage.PLAYER_EXTRACTION,
                        reason = "NULL_EXTRACTED_STREAM",
                    )
                    return@withLock Result.failure(
                        StreamExtractionFailureException(
                            summary,
                            summary.formatForUser("InnerTubeX returned no playable stream for this song."),
                        ),
                    )
                }

                val resolved = extracted.toResolvedStream(videoId)
                    ?: run {
                        val summary = buildDiagnosticsSummary(
                            stage = StreamFailureStage.TRANSPORT_UNSUPPORTED,
                            reason = "NO_COMPATIBLE_TRANSPORT",
                            diagnostics = extracted.streamDiagnostics,
                        )
                        return@withLock Result.failure(
                            StreamExtractionFailureException(
                                summary,
                                summary.formatForUser("Extracted format has no compatible ExoPlayer URL or SABR bootstrap."),
                            ),
                        )
                    }

                cache[videoId] = resolved
                Log.i(
                    TAG,
                    "Resolved videoId=$videoId transport=${resolved.transport} client=${resolved.clientName} " +
                        "profile=${resolved.profileId} itag=${resolved.itag} mime=${resolved.mimeType} " +
                        "boundedRange=${resolved.requireBoundedRange} rangeChunks=${resolved.useRangeChunks}",
                )
                Result.success(resolved)
            } catch (e: StreamResolveException) {
                val initSnapshot = initStatusProvider().toSanitizedSummary()
                val stage = classifyFailureStage(
                    reason = e.reason,
                    attemptOutcomes = e.diagnostics?.attempts.orEmpty().map { it.outcome },
                    message = e.message,
                )
                val summary = buildDiagnosticsSummary(
                    stage = stage,
                    reason = e.reason.name,
                    diagnostics = e.diagnostics,
                    initStatusSummary = initSnapshot,
                )
                val userMsg = summary.formatForUser(e.toUserMessage(stage))
                Log.w(
                    TAG,
                    "StreamResolveException videoId=$videoId stage=${stage.name} reason=${e.reason.name} " +
                        "authWatch=${summary.usedAuthenticatedWatchPage} init=[$initSnapshot] " +
                        "attempts=${summary.attempts}",
                )
                Result.failure(StreamExtractionFailureException(summary, userMsg, e))
            } catch (e: Exception) {
                val initSnapshot = initStatusProvider().toSanitizedSummary()
                val safeDetail = InnerTubeLogSanitizer.sanitize(e.message)
                val stage = classifyThrowableStage(e, safeDetail)
                val summary = StreamDiagnosticSummary(
                    stage = stage,
                    reason = e::class.simpleName ?: "ERROR",
                    initStatusSummary = initSnapshot,
                )
                val baseMsg = if (safeDetail.isNotBlank()) safeDetail else "Stream extraction failed."
                val userMsg = summary.formatForUser(baseMsg)
                Log.e(TAG, "Extraction error videoId=$videoId init=[$initSnapshot] $userMsg")
                Result.failure(StreamExtractionFailureException(summary, userMsg, e))
            }
        }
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
    ): StreamDiagnosticSummary {
        val attempts = diagnostics?.attempts.orEmpty().map { attempt ->
            val outcome = InnerTubeLogSanitizer.sanitize(attempt.outcome, maxLength = 96)
            "${attempt.clientName}($outcome)"
        }
        return StreamDiagnosticSummary(
            stage = stage,
            reason = reason,
            attempts = attempts,
            usedAuthenticatedWatchPage = diagnostics?.usedAuthenticatedWatchPage == true,
            initStatusSummary = initStatusSummary,
        )
    }

    private fun StreamResolveException.toUserMessage(stage: StreamFailureStage): String = when {
        stage == StreamFailureStage.PO_TOKEN_OR_ATTESTATION ->
            "No PO-token provider is configured for YouTube playback clients that require attestation."
        stage == StreamFailureStage.AUTH_REQUIRED ->
            "This track requires a signed-in YouTube account on available playback clients."
        stage == StreamFailureStage.CONTENT_UNSUPPORTED ->
            "Available playback clients do not support this track's content type."
        stage == StreamFailureStage.CONFIG_OR_CIPHER ->
            "Player cipher or config resolution failed for this track."
        reason == StreamResolveException.Reason.AGE_RESTRICTED ->
            "This track is age-restricted on YouTube Music."
        reason == StreamResolveException.Reason.UNAVAILABLE ->
            "This track is unavailable in your region or was removed."
        reason == StreamResolveException.Reason.EXPLICIT_UNSUPPORTED ->
            "Explicit playback is restricted for this track."
        reason == StreamResolveException.Reason.NO_MUSIC_VIDEO ->
            "No playable audio version was found for this item."
        reason == StreamResolveException.Reason.NETWORK ->
            "Network error while extracting audio stream."
        reason == StreamResolveException.Reason.NO_PLAYABLE_STREAM ->
            "No compatible audio stream found for this track."
        else -> InnerTubeLogSanitizer.sanitize(message).ifBlank { "Could not extract audio stream." }
    }

    companion object {
        private const val TAG = "AudioStreamResolver"

        const val SCHEME = "innertubex"
        const val PREFIX = "innertubex://"
        const val PREFIX_HLS = "innertubex-hls://"
        const val PREFIX_RANGE = "innertubex-range://"
        const val PREFIX_SABR = "innertubex-sabr://"

        private val VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")

        fun classifyFailureStage(
            reason: StreamResolveException.Reason,
            attemptOutcomes: List<String>,
            message: String?,
        ): StreamFailureStage {
            if (reason == StreamResolveException.Reason.NETWORK) {
                return StreamFailureStage.NETWORK
            }
            val outcomes = attemptOutcomes.map { it.lowercase() }
            val msg = message.orEmpty().lowercase()

            fun String.isPoTokenSignal(): Boolean =
                contains("po-token") ||
                    contains("po token") ||
                    contains("po_token") ||
                    contains("potoken") ||
                    contains("gvs") ||
                    contains("attestation") ||
                    contains("botguard")

            fun String.isCipherSignal(): Boolean =
                contains("cipher") ||
                    contains("quackjs") ||
                    contains("quack") ||
                    contains("player_js") ||
                    contains("player config") ||
                    contains("signature transform") ||
                    contains("n-transform") ||
                    contains("reload_player")

            fun String.isAuthSignal(): Boolean =
                contains("login required") ||
                    contains("uploads require login") ||
                    contains("sign in")

            fun String.isContentUnsupportedSignal(): Boolean =
                contains("content type unsupported")

            val poTokenCount = outcomes.count { it.isPoTokenSignal() }
            val cipherCount = outcomes.count { it.isCipherSignal() }
            val authCount = outcomes.count { it.isAuthSignal() }
            val contentCount = outcomes.count { it.isContentUnsupportedSignal() }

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
                e is java.io.IOException || lower.contains("timeout") || lower.contains("resolve host") ->
                    StreamFailureStage.NETWORK
                lower.contains("po-token") ||
                    lower.contains("po token") ||
                    lower.contains("po_token") ||
                    lower.contains("potoken") ||
                    lower.contains("attestation") ||
                    lower.contains("botguard") ->
                    StreamFailureStage.PO_TOKEN_OR_ATTESTATION
                lower.contains("cipher") ||
                    lower.contains("quack") ||
                    lower.contains("player config") ||
                    lower.contains("signature transform") ||
                    lower.contains("n-transform") ->
                    StreamFailureStage.CONFIG_OR_CIPHER
                lower.contains("login required") ->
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
