package com.example.playback

import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import com.example.data.remote.AudioStreamResolver
import com.example.data.remote.InnerTubeLogSanitizer
import com.example.data.remote.ResolvedAudioStream
import com.example.data.remote.StreamFailureStage
import com.metrolist.innertubex.InnerTubeLogger
import com.metrolist.innertubex.sabr.ExperimentalSabrApi
import com.metrolist.innertubex.sabr.SabrAudioStream
import com.metrolist.innertubex.sabr.SabrFailureKind
import com.metrolist.innertubex.sabr.SabrProtocolException
import io.ktor.client.HttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Builds a DefaultHttpDataSource.Factory configured with InnerTubeX per-stream headers
 * and cross-protocol redirects. Never logs header values or signed URLs.
 */
@OptIn(UnstableApi::class)
fun buildStreamHttpFactory(headers: Map<String, String>): DefaultHttpDataSource.Factory {
    val factory = DefaultHttpDataSource.Factory()
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(15_000)
        .setReadTimeoutMs(25_000)

    if (headers.isNotEmpty()) {
        factory.setDefaultRequestProperties(headers)
    }

    val userAgent = headers.entries
        .firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }
        ?.value
    if (!userAgent.isNullOrBlank()) {
        factory.setUserAgent(userAgent)
    }
    return factory
}

/**
 * Media3 DataSource that serves YouTube streams requiring bounded byte-range requests
 * (`requireBoundedRange == true || useRangeChunks == true`) in chunks of [rangeChunkSizeBytes].
 * Prevents throttling / HTTP 403 rejections caused by open-ended GET requests.
 */
@OptIn(UnstableApi::class)
class BoundedRangeDataSource(
    private val resolved: ResolvedAudioStream,
    private val streamResolver: AudioStreamResolver,
) : DataSource {

    companion object {
        private const val TAG = "BoundedRangeDS"
        private const val DEFAULT_CHUNK_BYTES = 512_000L
        private const val MIN_CHUNK_BYTES = 64_000L
        private const val MAX_CHUNK_BYTES = 4_000_000L
    }

    private val transferListeners = mutableListOf<TransferListener>()
    private val httpFactory = buildStreamHttpFactory(resolved.headers)
    private var currentHttpSource: DefaultHttpDataSource? = null

    private var basePosition: Long = 0L
    private var bytesRemainingTotal: Long = C.LENGTH_UNSET.toLong()
    private var currentChunkRemaining: Long = 0L
    private var nextChunkStart: Long = 0L
    private var openedUri: Uri? = null
    private var lastResponseHeaders: Map<String, List<String>> = emptyMap()

    private val chunkSize: Long = resolved.rangeChunkSizeBytes
        .takeIf { it > 0L }
        ?.coerceIn(MIN_CHUNK_BYTES, MAX_CHUNK_BYTES)
        ?: DEFAULT_CHUNK_BYTES

    override fun addTransferListener(transferListener: TransferListener) {
        transferListeners.add(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        basePosition = dataSpec.position
        nextChunkStart = dataSpec.position
        openedUri = Uri.parse(resolved.url)

        val knownTotal = resolved.contentLengthBytes?.takeIf { it > 0L }
        bytesRemainingTotal = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            knownTotal != null -> (knownTotal - dataSpec.position).coerceAtLeast(0L)
            else -> C.LENGTH_UNSET.toLong()
        }

        openNextChunk()
        return bytesRemainingTotal
    }

    private fun openNextChunk() {
        closeChunk()
        if (bytesRemainingTotal == 0L) {
            currentChunkRemaining = 0L
            return
        }

        val requestLen = if (bytesRemainingTotal != C.LENGTH_UNSET.toLong()) {
            minOf(chunkSize, bytesRemainingTotal)
        } else {
            chunkSize
        }

        val chunkSpec = DataSpec.Builder()
            .setUri(openedUri ?: Uri.parse(resolved.url))
            .setPosition(nextChunkStart)
            .setLength(requestLen)
            .build()

        val http = httpFactory.createDataSource()
        transferListeners.forEach { http.addTransferListener(it) }
        currentHttpSource = http

        val openedLen = try {
            http.open(chunkSpec)
        } catch (e: HttpDataSource.InvalidResponseCodeException) {
            if (e.responseCode == 403 || e.responseCode == 410) {
                streamResolver.invalidate(resolved.videoId)
            }
            Log.w(TAG, "Chunk HTTP ${e.responseCode} for videoId=${resolved.videoId}")
            throw IOException("[${StreamFailureStage.STREAM_OPEN.label}] HTTP ${e.responseCode} opening audio range.", e)
        } catch (e: IOException) {
            Log.w(TAG, "Chunk open I/O error videoId=${resolved.videoId}: ${InnerTubeLogSanitizer.sanitize(e.message)}")
            throw IOException("[${StreamFailureStage.STREAM_OPEN.label}] Failed to open audio range.", e)
        }

        lastResponseHeaders = http.responseHeaders
        currentChunkRemaining = if (openedLen != C.LENGTH_UNSET.toLong()) openedLen else requestLen
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemainingTotal == 0L) return C.RESULT_END_OF_INPUT

        if (currentChunkRemaining <= 0L) {
            openNextChunk()
            if (currentChunkRemaining <= 0L) return C.RESULT_END_OF_INPUT
        }

        val toRead = minOf(length.toLong(), currentChunkRemaining).toInt()
        val read = currentHttpSource?.read(buffer, offset, toRead) ?: C.RESULT_END_OF_INPUT
        if (read == C.RESULT_END_OF_INPUT) {
            // Reached end of current chunk or file
            if (bytesRemainingTotal != C.LENGTH_UNSET.toLong() && bytesRemainingTotal > 0L) {
                currentChunkRemaining = 0L
                return read(buffer, offset, length)
            }
            return C.RESULT_END_OF_INPUT
        }

        nextChunkStart += read
        currentChunkRemaining -= read
        if (bytesRemainingTotal != C.LENGTH_UNSET.toLong()) {
            bytesRemainingTotal = (bytesRemainingTotal - read).coerceAtLeast(0L)
        }
        return read
    }

    override fun getUri(): Uri? = openedUri

    override fun getResponseHeaders(): Map<String, List<String>> = lastResponseHeaders

    private fun closeChunk() {
        runCatching { currentHttpSource?.close() }
        currentHttpSource = null
    }

    override fun close() {
        closeChunk()
    }
}

/**
 * Media3 DataSource adapter over InnerTubeX v0.14.0's [SabrAudioStream].
 * Collects SABR/UMP audio bytes off the loader thread into a bounded queue with backpressure
 * and reports sanitized [SabrProtocolException] diagnostics.
 *
 * Note: InnerTubeX's SabrAudioStream yields sequential bytes from the session start.
 * Forward seeks skip ahead in the stream; backward seeks fail cleanly unless starting at 0.
 */
@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalSabrApi::class)
class SabrDataSource(
    private val httpClient: HttpClient,
    private val resolved: ResolvedAudioStream,
    private val logger: InnerTubeLogger,
    private val streamResolver: AudioStreamResolver,
) : DataSource {

    companion object {
        private const val TAG = "SabrDataSource"
        private const val QUEUE_CAPACITY = 48
        private val EOF_MARKER = ByteArray(0)
    }

    private val transferListeners = mutableListOf<TransferListener>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var collectorJob: Job? = null
    private val chunkQueue = LinkedBlockingQueue<ByteArray>(QUEUE_CAPACITY)
    private val ended = AtomicBoolean(false)
    private val failureRef = AtomicReference<Throwable?>(null)

    private var currentBuffer: ByteArray? = null
    private var currentOffset: Int = 0
    private var bytesReadTotal: Long = 0L
    private var openedUri: Uri? = null

    override fun addTransferListener(transferListener: TransferListener) {
        transferListeners.add(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val bootstrap = resolved.sabrBootstrap
            ?: throw IOException("[${StreamFailureStage.TRANSPORT_UNSUPPORTED.label}] Missing SABR bootstrap metadata.")

        closeStream()
        openedUri = Uri.parse(resolved.schemeUri)
        chunkQueue.clear()
        ended.set(false)
        failureRef.set(null)
        currentBuffer = null
        currentOffset = 0
        bytesReadTotal = 0L

        val sabrStream = SabrAudioStream(
            httpClient = httpClient,
            bootstrap = bootstrap,
            onResponse = { diag ->
                val cat = InnerTubeLogSanitizer.sanitize(diag.failureCategory, maxLength = 48)
                Log.d(
                    TAG,
                    "SABR diag videoId=${resolved.videoId} http=${diag.httpStatus} " +
                        "prot=${diag.protectionStatus} segs=${diag.cumulativeSegmentCount} " +
                        "bytes=${diag.cumulativeMediaBytes} cat=$cat",
                )
            },
            logger = logger,
        )

        collectorJob = scope.launch {
            try {
                sabrStream.bytes().collect { chunk ->
                    if (chunk.isNotEmpty()) {
                        chunkQueue.put(chunk)
                    }
                }
                ended.set(true)
                chunkQueue.offer(EOF_MARKER)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SabrProtocolException) {
                val stage = when (e.kind) {
                    SabrFailureKind.ATTESTATION_REQUIRED -> StreamFailureStage.PO_TOKEN_OR_ATTESTATION
                    SabrFailureKind.RELOAD_PLAYER -> StreamFailureStage.CONFIG_OR_CIPHER
                    SabrFailureKind.PROTOCOL -> StreamFailureStage.STREAM_OPEN
                }
                if (e.httpStatusCode == 403 || e.kind == SabrFailureKind.RELOAD_PLAYER) {
                    streamResolver.invalidate(resolved.videoId)
                }
                val safeMsg = InnerTubeLogSanitizer.sanitize(e.message)
                failureRef.set(
                    IOException(
                        "[${stage.label}: SABR_${e.kind.name}] " +
                            safeMsg.ifBlank { "SABR audio session rejected." },
                        e,
                    ),
                )
                ended.set(true)
                chunkQueue.offer(EOF_MARKER)
            } catch (e: Exception) {
                val safeMsg = InnerTubeLogSanitizer.sanitize(e.message)
                failureRef.set(
                    IOException(
                        "[${StreamFailureStage.STREAM_OPEN.label}: SABR] " +
                            safeMsg.ifBlank { "SABR audio streaming failed." },
                        e,
                    ),
                )
                ended.set(true)
                chunkQueue.offer(EOF_MARKER)
            }
        }

        // Skip forward if ExoPlayer requested a non-zero offset within this sequential SABR stream
        if (dataSpec.position > 0L) {
            var remainingToSkip = dataSpec.position
            val discard = ByteArray(16_384)
            while (remainingToSkip > 0L) {
                val toRead = minOf(discard.size.toLong(), remainingToSkip).toInt()
                val skipped = read(discard, 0, toRead)
                if (skipped == C.RESULT_END_OF_INPUT) break
                remainingToSkip -= skipped
            }
        }

        return resolved.contentLengthBytes?.takeIf { it > dataSpec.position }
            ?.let { it - dataSpec.position }
            ?: C.LENGTH_UNSET.toLong()
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0

        while (true) {
            failureRef.get()?.let { err ->
                throw if (err is IOException) err else IOException(err.message, err)
            }

            val active = currentBuffer
            if (active != null && currentOffset < active.size) {
                val copyLen = minOf(length, active.size - currentOffset)
                System.arraycopy(active, currentOffset, buffer, offset, copyLen)
                currentOffset += copyLen
                bytesReadTotal += copyLen
                if (currentOffset >= active.size) {
                    currentBuffer = null
                    currentOffset = 0
                }
                return copyLen
            }

            if (ended.get() && chunkQueue.isEmpty()) {
                return C.RESULT_END_OF_INPUT
            }

            val next = try {
                chunkQueue.poll(25, TimeUnit.SECONDS)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw IOException("SABR stream read interrupted.", e)
            }

            if (next == null) {
                throw IOException("[${StreamFailureStage.NETWORK.label}] Timed out waiting for SABR audio data.")
            }
            if (next === EOF_MARKER) {
                failureRef.get()?.let { err ->
                    throw if (err is IOException) err else IOException(err.message, err)
                }
                return C.RESULT_END_OF_INPUT
            }
            currentBuffer = next
            currentOffset = 0
        }
    }

    override fun getUri(): Uri? = openedUri

    override fun getResponseHeaders(): Map<String, List<String>> = emptyMap()

    private fun closeStream() {
        collectorJob?.cancel()
        collectorJob = null
        chunkQueue.clear()
        currentBuffer = null
        currentOffset = 0
    }

    override fun close() {
        closeStream()
    }
}
