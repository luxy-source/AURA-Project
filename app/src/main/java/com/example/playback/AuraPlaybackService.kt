package com.example.playback

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.example.AuraApplication
import com.example.MainActivity
import com.example.R
import com.example.data.remote.AudioStreamResolver
import com.example.data.remote.InnerTubeLogSanitizer
import com.example.data.remote.StreamFailureStage
import com.example.data.remote.StreamTransport
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.metrolist.innertubex.InnerTubeLogger
import io.ktor.client.HttpClient
import kotlinx.coroutines.runBlocking
import java.io.IOException

/**
 * Background Media3 MediaSessionService supporting:
 * - Local files (`file://`, `content://`) via DefaultMediaSourceFactory
 * - Direct progressive YouTube Music streams (`innertubex://<videoId>`)
 * - Bounded byte-range YouTube Music streams (`innertubex-range://<videoId>`)
 * - HLS playlists (`innertubex-hls://<videoId>`) via HlsMediaSource
 * - SABR/UMP audio streams (`innertubex-sabr://<videoId>`) via SabrAudioStream adapter
 */
class AuraPlaybackService : MediaSessionService() {

    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null

    companion object {
        const val CHANNEL_ID = "aura_playback_channel"
        const val CMD_SET_SKIP_SILENCE = "com.example.aura.SET_SKIP_SILENCE"
        const val ARG_SKIP_SILENCE = "skip_silence"
        const val CMD_SET_VOLUME_FACTOR = "com.example.aura.SET_VOLUME_FACTOR"
        const val ARG_VOLUME_FACTOR = "volume_factor"
        const val CMD_ATTACH_EQ = "com.example.aura.ATTACH_EQ"
        const val ERR_HLS_REQUIRES_REPREPARE = "AURA_HLS_REPREPARE"
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        createPlaybackNotificationChannel()

        val auraApp = application as? AuraApplication
        val streamResolver = auraApp?.audioStreamResolver
        val provider = auraApp?.innerTubeXClientProvider

        val mediaSourceFactory = AuraMediaSourceFactory(
            defaultFactory = DefaultMediaSourceFactory(DefaultDataSource.Factory(this)),
            streamResolver = streamResolver,
            httpClient = provider?.httpClient,
            logger = provider?.logger,
        )

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val exoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        val eqManager = auraApp?.equalizerManager
        exoPlayer.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                eqManager?.attachToSession(audioSessionId)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    eqManager?.attachToSession(exoPlayer.audioSessionId)
                }
            }
        })

        if (exoPlayer.audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
            eqManager?.attachToSession(exoPlayer.audioSessionId)
        }

        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val callback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
            ): MediaSession.ConnectionResult {
                val base = super.onConnect(session, controller)
                val sessionCommands = base.availableSessionCommands.buildUpon()
                    .add(SessionCommand(CMD_SET_SKIP_SILENCE, Bundle.EMPTY))
                    .add(SessionCommand(CMD_SET_VOLUME_FACTOR, Bundle.EMPTY))
                    .add(SessionCommand(CMD_ATTACH_EQ, Bundle.EMPTY))
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                    .setAvailablePlayerCommands(base.availablePlayerCommands)
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle,
            ): ListenableFuture<SessionResult> {
                when (customCommand.customAction) {
                    CMD_SET_SKIP_SILENCE -> {
                        exoPlayer.skipSilenceEnabled = args.getBoolean(ARG_SKIP_SILENCE, false)
                    }
                    CMD_SET_VOLUME_FACTOR -> {
                        exoPlayer.volume = args.getFloat(ARG_VOLUME_FACTOR, 1f).coerceIn(0f, 1f)
                    }
                    CMD_ATTACH_EQ -> {
                        eqManager?.attachToSession(exoPlayer.audioSessionId)
                    }
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
        }

        val session = MediaSession.Builder(this, exoPlayer)
            .setSessionActivity(sessionActivityPendingIntent)
            .setCallback(callback)
            .build()

        player = exoPlayer
        mediaSession = session
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val current = mediaSession?.player
        if (current == null || !current.playWhenReady || current.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        (application as? AuraApplication)?.equalizerManager?.releaseEffects()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        player = null
        super.onDestroy()
    }

    private fun createPlaybackNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_playback),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notification_channel_playback_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }
}

/**
 * Routes each MediaItem to the right Media3 MediaSource according to InnerTubeX transport:
 * - HLS -> HlsMediaSource with per-stream headers
 * - BOUNDED_RANGE -> ProgressiveMediaSource backed by BoundedRangeDataSource
 * - SABR -> ProgressiveMediaSource backed by SabrDataSource
 * - DIRECT / dynamic -> ProgressiveMediaSource backed by DynamicInnerTubeXDataSource
 * - Local files -> DefaultMediaSourceFactory
 */
@OptIn(UnstableApi::class)
private class AuraMediaSourceFactory(
    private val defaultFactory: DefaultMediaSourceFactory,
    private val streamResolver: AudioStreamResolver?,
    private val httpClient: HttpClient?,
    private val logger: InnerTubeLogger?,
) : MediaSource.Factory {

    override fun setDrmSessionManagerProvider(
        drmSessionManagerProvider: DrmSessionManagerProvider,
    ): MediaSource.Factory {
        defaultFactory.setDrmSessionManagerProvider(drmSessionManagerProvider)
        return this
    }

    override fun setLoadErrorHandlingPolicy(
        loadErrorHandlingPolicy: LoadErrorHandlingPolicy,
    ): MediaSource.Factory {
        defaultFactory.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
        return this
    }

    override fun getSupportedTypes(): IntArray = defaultFactory.supportedTypes

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val uriString = mediaItem.localConfiguration?.uri?.toString().orEmpty()
        val videoId = AudioStreamResolver.extractVideoId(uriString)
            ?: return defaultFactory.createMediaSource(mediaItem)

        val resolver = streamResolver
        val cached = resolver?.getCached(videoId)

        // Explicit HLS transport -> HlsMediaSource with real manifest URL + headers
        if ((uriString.startsWith(AudioStreamResolver.PREFIX_HLS) ||
                mediaItem.localConfiguration?.mimeType == MimeTypes.APPLICATION_M3U8) &&
            cached != null &&
            cached.transport == StreamTransport.HLS
        ) {
            val hlsItem = mediaItem.buildUpon()
                .setUri(Uri.parse(cached.url))
                .setMimeType(MimeTypes.APPLICATION_M3U8)
                .build()
            return HlsMediaSource.Factory(buildStreamHttpFactory(cached.headers))
                .setAllowChunklessPreparation(true)
                .createMediaSource(hlsItem)
        }

        // Dynamic progressive / bounded-range / SABR DataSource (runs extraction on ExoPlayer's loader thread)
        val dsFactory = DataSource.Factory {
            DynamicInnerTubeXDataSource(
                streamResolver = resolver,
                httpClient = httpClient,
                logger = logger,
            )
        }
        return ProgressiveMediaSource.Factory(dsFactory).createMediaSource(mediaItem)
    }
}

/**
 * Resolves `innertubex*://<videoId>` on ExoPlayer's loader thread and delegates cleanly to:
 * - DefaultHttpDataSource for DIRECT_PROGRESSIVE
 * - BoundedRangeDataSource for BOUNDED_RANGE
 * - SabrDataSource for SABR
 * If an un-prefetched queued item turns out to be HLS, signals PlayerController to re-prepare
 * it with HlsMediaSource.
 */
@OptIn(UnstableApi::class)
private class DynamicInnerTubeXDataSource(
    private val streamResolver: AudioStreamResolver?,
    private val httpClient: HttpClient?,
    private val logger: InnerTubeLogger?,
) : DataSource {

    private var activeDelegate: DataSource? = null
    private val transferListeners = mutableListOf<TransferListener>()

    override fun addTransferListener(transferListener: TransferListener) {
        transferListeners.add(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val videoId = AudioStreamResolver.extractVideoId(dataSpec.uri.toString())
            ?: throw IOException("[${StreamFailureStage.INVALID_VIDEO_ID.label}] Missing YouTube Music videoId.")

        val resolver = streamResolver
            ?: throw IOException("[${StreamFailureStage.CONFIG_OR_CIPHER.label}] InnerTubeX resolver unavailable.")

        val resolved = runBlocking { resolver.resolve(videoId) }.getOrElse { err ->
            throw IOException(err.message ?: "[${StreamFailureStage.PLAYER_EXTRACTION.label}] Stream extraction failed.", err)
        }

        val delegate: DataSource = when (resolved.transport) {
            StreamTransport.HLS -> {
                // DefaultMediaSourceFactory / DynamicDataSource cannot parse M3U8 playlists;
                // signal PlayerController to re-prepare this item with HlsMediaSource.
                throw IOException(AuraPlaybackService.ERR_HLS_REQUIRES_REPREPARE)
            }
            StreamTransport.BOUNDED_RANGE -> {
                BoundedRangeDataSource(
                    resolved = resolved,
                    streamResolver = resolver,
                )
            }
            StreamTransport.SABR -> {
                val client = httpClient
                    ?: throw IOException("[${StreamFailureStage.TRANSPORT_UNSUPPORTED.label}] HTTP client unavailable for SABR.")
                val log = logger
                    ?: throw IOException("[${StreamFailureStage.TRANSPORT_UNSUPPORTED.label}] Logger unavailable for SABR.")
                SabrDataSource(
                    httpClient = client,
                    resolved = resolved,
                    logger = log,
                    streamResolver = resolver,
                )
            }
            StreamTransport.DIRECT_PROGRESSIVE -> {
                buildStreamHttpFactory(resolved.headers).createDataSource()
            }
        }

        transferListeners.forEach { delegate.addTransferListener(it) }
        activeDelegate = delegate

        val targetSpec = if (resolved.transport == StreamTransport.DIRECT_PROGRESSIVE) {
            dataSpec.buildUpon().setUri(Uri.parse(resolved.url)).build()
        } else {
            dataSpec
        }

        return try {
            delegate.open(targetSpec)
        } catch (e: HttpDataSource.InvalidResponseCodeException) {
            if (e.responseCode == 403 || e.responseCode == 410) {
                resolver.invalidate(videoId)
            }
            throw IOException("[${StreamFailureStage.STREAM_OPEN.label}] HTTP ${e.responseCode} opening audio stream.", e)
        } catch (e: IOException) {
            if (e.message == AuraPlaybackService.ERR_HLS_REQUIRES_REPREPARE) throw e
            val safe = InnerTubeLogSanitizer.sanitize(e.message)
            throw IOException(
                safe.ifBlank { "[${StreamFailureStage.STREAM_OPEN.label}] Failed to open audio stream." },
                e,
            )
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        return activeDelegate?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT
    }

    override fun getUri(): Uri? = activeDelegate?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        activeDelegate?.responseHeaders ?: emptyMap()

    override fun close() {
        try {
            activeDelegate?.close()
        } finally {
            activeDelegate = null
        }
    }
}
