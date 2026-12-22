package com.example.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.example.data.model.RepeatMode
import com.example.data.model.SleepTimerOption
import com.example.data.model.Track
import com.example.data.remote.AudioStreamResolver
import com.example.data.remote.InnerTubeLogSanitizer
import com.example.data.remote.ResolvedAudioStream
import com.example.data.remote.StreamExtractionFailureException
import com.example.data.remote.StreamFailureStage
import com.example.data.remote.StreamTransport
import com.example.data.remote.SubsystemHealthStatus
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PlaybackUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isResolvingStream: Boolean = false,
    val activeStreamBadge: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val sleepTimerOption: SleepTimerOption = SleepTimerOption.OFF,
    val sleepTimerRemainingMs: Long = 0L,
    val errorMessage: String? = null,
    val errorStage: String? = null,
    val lastPlaybackErrorCode: String? = null,
    val engineHealth: SubsystemHealthStatus = SubsystemHealthStatus.UNAVAILABLE,
    val isConnected: Boolean = false,
)

class PlayerController(
    private val context: Context,
    private val streamResolver: AudioStreamResolver? = null,
    private val onTrackStarted: (String) -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var progressJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var resolveJob: Job? = null
    private var pendingTrackAction: (() -> Unit)? = null
    private var streamExpiryRetryTrackId: String? = null

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update {
                it.copy(
                    isPlaying = isPlaying,
                    isResolvingStream = if (isPlaying) false else it.isResolvingStream,
                )
            }
            if (isPlaying) {
                startProgressLoop()
            } else {
                stopProgressLoop()
                syncPositionNow()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val ready = playbackState == Player.STATE_READY
            _state.update {
                it.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    isResolvingStream = if (ready) false else it.isResolvingStream,
                    durationMs = (mediaController?.duration ?: 0L).takeIf { d -> d > 0L }
                        ?: it.currentTrack?.durationMs ?: 0L,
                )
            }
            if (ready) {
                streamExpiryRetryTrackId = null
                _state.update { it.copy(engineHealth = SubsystemHealthStatus.READY, lastPlaybackErrorCode = null) }
                syncPositionNow()
                sendCustomCommand(AuraPlaybackService.CMD_ATTACH_EQ, Bundle.EMPTY)
                _state.value.currentTrack?.let { updateStreamBadge(it) }
            }
            if (playbackState == Player.STATE_ENDED &&
                _state.value.sleepTimerOption == SleepTimerOption.END_OF_TRACK
            ) {
                cancelSleepTimer()
                mediaController?.pause()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val ctrl = mediaController ?: return
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                _state.value.sleepTimerOption == SleepTimerOption.END_OF_TRACK
            ) {
                cancelSleepTimer()
                ctrl.pause()
                return
            }

            val id = mediaItem?.mediaId ?: return
            val queue = _state.value.queue
            val matchedIndex = queue.indexOfFirst { it.id == id }
            val matchedTrack = queue.getOrNull(matchedIndex)
            val isRemote = matchedTrack?.let { AudioStreamResolver.isInnerTubeXUri(it.uri) } == true
            _state.update {
                it.copy(
                    currentTrack = matchedTrack ?: it.currentTrack,
                    currentIndex = if (matchedIndex >= 0) matchedIndex else ctrl.currentMediaItemIndex,
                    positionMs = 0L,
                    durationMs = matchedTrack?.durationMs ?: (ctrl.duration.takeIf { d -> d > 0L } ?: 0L),
                    isResolvingStream = isRemote && streamResolver?.getCached(id) == null,
                    activeStreamBadge = if (isRemote) streamResolver?.getCached(id)?.qualityBadge else null,
                    errorMessage = null,
                    errorStage = null,
                )
            }
            matchedTrack?.let {
                onTrackStarted(it.id)
                updateStreamBadge(it)
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _state.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            val mapped = when (repeatMode) {
                Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                else -> RepeatMode.OFF
            }
            _state.update { it.copy(repeatMode = mapped) }
        }

        override fun onPlayerError(error: PlaybackException) {
            val fullChain = generateSequence<Throwable>(error) { it.cause }
                .mapNotNull { it.message?.takeIf(String::isNotBlank) }
                .toList()

            // If an auto-advanced un-prefetched track turned out to be HLS, seamlessly re-prepare it with HlsMediaSource
            if (fullChain.any { it.contains(AuraPlaybackService.ERR_HLS_REQUIRES_REPREPARE) }) {
                val track = _state.value.currentTrack
                val idx = _state.value.currentIndex
                val queue = _state.value.queue
                if (track != null && idx in queue.indices) {
                    val cached = streamResolver?.getCached(track.id)
                    val ctrl = mediaController
                    if (cached != null && ctrl != null) {
                        val hlsItem = track.toMediaItem(resolved = cached)
                        ctrl.replaceMediaItem(idx, hlsItem)
                        ctrl.seekTo(idx, 0L)
                        ctrl.prepare()
                        ctrl.play()
                        return
                    }
                }
            }

            val rawMessage = fullChain.lastOrNull()
            val sanitized = InnerTubeLogSanitizer.sanitize(rawMessage)
            val combinedLower = fullChain.joinToString(" | ").lowercase()
            val isStreamExpired = error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                combinedLower.contains("http 403") ||
                combinedLower.contains("http 410") ||
                combinedLower.contains("reload_player") ||
                combinedLower.contains("403") && combinedLower.contains("range") ||
                combinedLower.contains("410") && combinedLower.contains("range")

            // Single-shot automatic recovery for expired signed URLs / SABR RELOAD_PLAYER
            // while preserving playback position.
            val currentTrack = _state.value.currentTrack
            val currentIdx = _state.value.currentIndex
            val queue = _state.value.queue
            val resolver = streamResolver
            val videoId = currentTrack?.let { AudioStreamResolver.extractVideoId(it.uri) }
            if (isStreamExpired &&
                currentTrack != null &&
                videoId != null &&
                resolver != null &&
                currentIdx in queue.indices &&
                streamExpiryRetryTrackId != currentTrack.id
            ) {
                val resumePositionMs = (mediaController?.currentPosition ?: _state.value.positionMs).coerceAtLeast(0L)
                streamExpiryRetryTrackId = currentTrack.id
                resolver.invalidate(videoId)
                playQueue(
                    tracks = queue,
                    startIndex = currentIdx,
                    shuffle = _state.value.shuffleEnabled,
                    forceRefreshStart = true,
                    startPositionMs = resumePositionMs,
                )
                return
            }

            val stage = when {
                sanitized.contains(StreamFailureStage.PO_TOKEN_OR_ATTESTATION.label, ignoreCase = true) ->
                    StreamFailureStage.PO_TOKEN_OR_ATTESTATION.label
                sanitized.contains(StreamFailureStage.AUTH_REQUIRED.label, ignoreCase = true) ->
                    StreamFailureStage.AUTH_REQUIRED.label
                sanitized.contains(StreamFailureStage.CONTENT_UNSUPPORTED.label, ignoreCase = true) ->
                    StreamFailureStage.CONTENT_UNSUPPORTED.label
                sanitized.contains(StreamFailureStage.CONFIG_OR_CIPHER.label, ignoreCase = true) ->
                    StreamFailureStage.CONFIG_OR_CIPHER.label
                sanitized.contains(StreamFailureStage.INVALID_VIDEO_ID.label, ignoreCase = true) ->
                    StreamFailureStage.INVALID_VIDEO_ID.label
                isStreamExpired ->
                    StreamFailureStage.STREAM_OPEN.label
                sanitized.contains(StreamFailureStage.STREAM_OPEN.label, ignoreCase = true) ->
                    StreamFailureStage.STREAM_OPEN.label
                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                    StreamFailureStage.NETWORK.label
                else -> StreamFailureStage.PLAYER_EXTRACTION.label
            }

            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    isResolvingStream = false,
                    engineHealth = SubsystemHealthStatus.FAILED,
                    lastPlaybackErrorCode = error.errorCodeName,
                    errorStage = stage,
                    errorMessage = sanitized.ifBlank {
                        "Playback failed (${error.errorCodeName}). Tap Retry."
                    },
                )
            }
        }
    }

    fun connect() {
        if (mediaController != null || controllerFuture != null) return
        val sessionToken = SessionToken(context, ComponentName(context, AuraPlaybackService::class.java))
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching {
                    val controller = future.get()
                    mediaController = controller
                    controller.addListener(playerListener)
                    _state.update {
                        it.copy(
                            isConnected = true,
                            engineHealth = SubsystemHealthStatus.READY,
                            isPlaying = controller.isPlaying,
                            shuffleEnabled = controller.shuffleModeEnabled,
                            repeatMode = when (controller.repeatMode) {
                                Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                                Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                                else -> RepeatMode.OFF
                            },
                        )
                    }
                    pendingTrackAction?.invoke()
                    pendingTrackAction = null
                }.onFailure { err ->
                    _state.update {
                        it.copy(
                            engineHealth = SubsystemHealthStatus.FAILED,
                            errorStage = "Media Service",
                            errorMessage = "Audio service unavailable: ${InnerTubeLogSanitizer.sanitize(err.message)}",
                        )
                    }
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    fun playQueue(
        tracks: List<Track>,
        startIndex: Int = 0,
        shuffle: Boolean = false,
        forceRefreshStart: Boolean = false,
        startPositionMs: Long = 0L,
    ) {
        if (tracks.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
        val startTrack = tracks[safeIndex]
        val videoId = AudioStreamResolver.extractVideoId(startTrack.uri)

        if (startPositionMs <= 0L) {
            streamExpiryRetryTrackId = null
        }

        resolveJob?.cancel()
        _state.update {
            it.copy(
                queue = tracks,
                currentIndex = safeIndex,
                currentTrack = startTrack,
                durationMs = startTrack.durationMs,
                positionMs = startPositionMs.coerceAtLeast(0L),
                isResolvingStream = videoId != null,
                activeStreamBadge = if (videoId != null && !forceRefreshStart) {
                    streamResolver?.getCached(videoId)?.qualityBadge
                } else {
                    null
                },
                errorMessage = null,
                errorStage = null,
                lastPlaybackErrorCode = null,
            )
        }

        val startPlayback: (ResolvedAudioStream?) -> Unit = { resolvedStart ->
            val action = {
                val ctrl = mediaController
                if (ctrl != null) {
                    val items = tracks.mapIndexed { idx, track ->
                        val resolved = if (idx == safeIndex) resolvedStart else streamResolver?.getCached(track.id)
                        track.toMediaItem(resolved = resolved)
                    }
                    ctrl.shuffleModeEnabled = shuffle
                    ctrl.setMediaItems(items, safeIndex, startPositionMs.coerceAtLeast(0L))
                    ctrl.prepare()
                    ctrl.play()
                    onTrackStarted(startTrack.id)
                    if (resolvedStart != null) {
                        _state.update {
                            it.copy(
                                isResolvingStream = false,
                                activeStreamBadge = resolvedStart.qualityBadge,
                            )
                        }
                    }
                }
            }
            if (mediaController != null) {
                action()
            } else {
                pendingTrackAction = action
                connect()
            }
        }

        // Pre-resolve the active YouTube Music track off the main thread so:
        // 1) videoId is validated before touching ExoPlayer
        // 2) exact transport (DIRECT / BOUNDED_RANGE / HLS / SABR) creates the right MediaSource
        // 3) sanitized failure stage diagnostics reach the UI immediately
        val resolver = streamResolver
        if (videoId != null && resolver != null) {
            resolveJob = scope.launch {
                val result = withContext(Dispatchers.IO) {
                    resolver.resolve(videoId = videoId, forceRefresh = forceRefreshStart)
                }
                if (_state.value.currentTrack?.id != startTrack.id) return@launch

                result.onSuccess { resolved ->
                    startPlayback(resolved)
                }.onFailure { err ->
                    val failure = err as? StreamExtractionFailureException
                    _state.update {
                        it.copy(
                            isPlaying = false,
                            isBuffering = false,
                            isResolvingStream = false,
                            errorStage = failure?.summary?.stage?.label ?: StreamFailureStage.PLAYER_EXTRACTION.label,
                            errorMessage = InnerTubeLogSanitizer.sanitize(err.message)
                                .ifBlank { "Unable to extract audio stream." },
                        )
                    }
                }
            }
        } else {
            startPlayback(null)
        }
    }

    fun retryCurrentTrack() {
        val queue = _state.value.queue
        val idx = _state.value.currentIndex
        if (queue.isEmpty() || idx !in queue.indices) return
        playQueue(queue, idx, shuffle = _state.value.shuffleEnabled, forceRefreshStart = true)
    }

    private fun updateStreamBadge(track: Track) {
        val videoId = AudioStreamResolver.extractVideoId(track.uri) ?: run {
            _state.update { it.copy(activeStreamBadge = null) }
            return
        }
        streamResolver?.getCached(videoId)?.let { cached ->
            _state.update { it.copy(activeStreamBadge = cached.qualityBadge, isResolvingStream = false) }
        }
    }

    fun preloadQueueIfEmpty(tracks: List<Track>) {
        if (_state.value.currentTrack != null || tracks.isEmpty()) return
        val first = tracks.first()
        _state.update {
            it.copy(
                queue = tracks,
                currentIndex = 0,
                currentTrack = first,
                durationMs = first.durationMs,
                positionMs = 0L,
            )
        }
        val action = {
            val ctrl = mediaController
            if (ctrl != null && ctrl.mediaItemCount == 0) {
                ctrl.setMediaItems(tracks.map { it.toMediaItem() }, 0, 0L)
                ctrl.prepare()
                ctrl.pause()
            }
        }
        if (mediaController != null) action() else {
            pendingTrackAction = action
            connect()
        }
    }

    fun syncTrackMetadata(allTracks: List<Track>) {
        val byId = allTracks.associateBy { it.id }
        _state.update { state ->
            val updatedQueue = state.queue.map { byId[it.id] ?: it }
            val updatedCurrent = state.currentTrack?.let { byId[it.id] ?: it }
            state.copy(queue = updatedQueue, currentTrack = updatedCurrent)
        }
    }

    fun updateFavoriteFlag(trackId: String, isFavorite: Boolean) {
        _state.update { state ->
            val updatedQueue = state.queue.map { if (it.id == trackId) it.copy(isFavorite = isFavorite) else it }
            val updatedCurrent = state.currentTrack?.let {
                if (it.id == trackId) it.copy(isFavorite = isFavorite) else it
            }
            state.copy(queue = updatedQueue, currentTrack = updatedCurrent)
        }
    }

    fun togglePlayPause() {
        if (_state.value.errorMessage != null && _state.value.currentTrack != null) {
            retryCurrentTrack()
            return
        }
        val ctrl = mediaController
        if (ctrl == null) {
            val queue = _state.value.queue
            if (queue.isNotEmpty()) playQueue(queue, _state.value.currentIndex.coerceAtLeast(0))
            return
        }
        if (ctrl.isPlaying) {
            ctrl.pause()
        } else {
            if (ctrl.playbackState == Player.STATE_ENDED) {
                ctrl.seekTo(0L)
            }
            if (ctrl.mediaItemCount == 0 && _state.value.queue.isNotEmpty()) {
                playQueue(_state.value.queue, _state.value.currentIndex.coerceAtLeast(0))
                return
            }
            ctrl.prepare()
            ctrl.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val ctrl = mediaController
        val maxDuration = (_state.value.durationMs).coerceAtLeast(1L)
        val target = positionMs.coerceIn(0L, maxDuration)
        _state.update { it.copy(positionMs = target) }
        ctrl?.seekTo(target)
    }

    fun seekToNext() {
        val queue = _state.value.queue
        if (queue.isEmpty()) return
        val nextIdx = if (_state.value.currentIndex < queue.lastIndex) {
            _state.value.currentIndex + 1
        } else {
            0
        }
        val ctrl = mediaController
        if (ctrl != null && ctrl.hasNextMediaItem() && !AudioStreamResolver.isInnerTubeXUri(queue[nextIdx].uri)) {
            ctrl.seekToNextMediaItem()
            ctrl.play()
        } else {
            playQueue(queue, nextIdx, shuffle = _state.value.shuffleEnabled)
        }
    }

    fun seekToPrevious() {
        val ctrl = mediaController
        if (ctrl != null && ctrl.currentPosition > 3_000L) {
            ctrl.seekTo(0L)
            _state.update { it.copy(positionMs = 0L) }
            return
        }
        val queue = _state.value.queue
        if (queue.isEmpty()) return
        val prevIdx = if (_state.value.currentIndex > 0) _state.value.currentIndex - 1 else 0
        if (ctrl != null && !AudioStreamResolver.isInnerTubeXUri(queue[prevIdx].uri)) {
            ctrl.seekTo(prevIdx, 0L)
            ctrl.play()
        } else {
            playQueue(queue, prevIdx, shuffle = _state.value.shuffleEnabled)
        }
    }

    fun toggleShuffle() {
        val ctrl = mediaController ?: return
        val next = !ctrl.shuffleModeEnabled
        ctrl.shuffleModeEnabled = next
        _state.update { it.copy(shuffleEnabled = next) }
    }

    fun cycleRepeatMode() {
        val ctrl = mediaController ?: return
        val next = when (_state.value.repeatMode) {
            RepeatMode.OFF -> Player.REPEAT_MODE_ALL
            RepeatMode.ALL -> Player.REPEAT_MODE_ONE
            RepeatMode.ONE -> Player.REPEAT_MODE_OFF
        }
        ctrl.repeatMode = next
    }

    fun jumpToQueueIndex(index: Int) {
        val queue = _state.value.queue
        if (index !in queue.indices) return
        val track = queue[index]
        if (AudioStreamResolver.isInnerTubeXUri(track.uri)) {
            playQueue(queue, index, shuffle = _state.value.shuffleEnabled)
            return
        }
        val ctrl = mediaController ?: return
        ctrl.seekTo(index, 0L)
        ctrl.play()
        _state.update {
            it.copy(
                currentIndex = index,
                currentTrack = track,
                positionMs = 0L,
                durationMs = track.durationMs,
                isResolvingStream = false,
                errorMessage = null,
                errorStage = null,
            )
        }
        onTrackStarted(track.id)
    }

    fun addToQueue(track: Track) {
        val current = _state.value.queue
        if (current.isEmpty()) {
            playQueue(listOf(track), 0)
            return
        }
        val updated = current + track
        _state.update { it.copy(queue = updated) }
        mediaController?.addMediaItem(track.toMediaItem())
    }

    fun removeFromQueue(index: Int) {
        val queue = _state.value.queue
        if (index !in queue.indices || queue.size <= 1) return
        val updated = queue.toMutableList().apply { removeAt(index) }
        val newCurrentIdx = when {
            index < _state.value.currentIndex -> _state.value.currentIndex - 1
            index == _state.value.currentIndex -> index.coerceAtMost(updated.lastIndex)
            else -> _state.value.currentIndex
        }
        _state.update {
            it.copy(
                queue = updated,
                currentIndex = newCurrentIdx,
                currentTrack = updated.getOrNull(newCurrentIdx),
            )
        }
        mediaController?.removeMediaItem(index)
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val queue = _state.value.queue
        if (fromIndex !in queue.indices || toIndex !in queue.indices || fromIndex == toIndex) return
        val updated = queue.toMutableList()
        val moved = updated.removeAt(fromIndex)
        updated.add(toIndex, moved)
        val curIdx = _state.value.currentIndex
        val newCurIdx = when {
            curIdx == fromIndex -> toIndex
            fromIndex < curIdx && toIndex >= curIdx -> curIdx - 1
            fromIndex > curIdx && toIndex <= curIdx -> curIdx + 1
            else -> curIdx
        }
        _state.update { it.copy(queue = updated, currentIndex = newCurIdx) }
        mediaController?.moveMediaItem(fromIndex, toIndex)
    }

    fun setSkipSilence(enabled: Boolean) {
        val args = Bundle().apply { putBoolean(AuraPlaybackService.ARG_SKIP_SILENCE, enabled) }
        sendCustomCommand(AuraPlaybackService.CMD_SET_SKIP_SILENCE, args)
    }

    fun setSleepTimer(option: SleepTimerOption) {
        sleepTimerJob?.cancel()
        setVolumeFactor(1f)
        if (option == SleepTimerOption.OFF) {
            _state.update { it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepTimerRemainingMs = 0L) }
            return
        }
        val duration = option.durationMs ?: return
        if (option == SleepTimerOption.END_OF_TRACK) {
            _state.update { it.copy(sleepTimerOption = option, sleepTimerRemainingMs = 0L) }
            return
        }

        _state.update { it.copy(sleepTimerOption = option, sleepTimerRemainingMs = duration) }
        sleepTimerJob = scope.launch {
            var remaining = duration
            while (remaining > 0L && isActive) {
                delay(1_000L)
                remaining = (remaining - 1_000L).coerceAtLeast(0L)
                _state.update { it.copy(sleepTimerRemainingMs = remaining) }
                if (remaining in 1L..5_000L) {
                    setVolumeFactor(remaining / 5_000f)
                }
            }
            if (isActive) {
                mediaController?.pause()
                setVolumeFactor(1f)
                _state.update { it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepTimerRemainingMs = 0L) }
            }
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        setVolumeFactor(1f)
        _state.update { it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepTimerRemainingMs = 0L) }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null, errorStage = null) }
    }

    fun release() {
        stopProgressLoop()
        sleepTimerJob?.cancel()
        resolveJob?.cancel()
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }

    private fun setVolumeFactor(factor: Float) {
        val args = Bundle().apply { putFloat(AuraPlaybackService.ARG_VOLUME_FACTOR, factor) }
        sendCustomCommand(AuraPlaybackService.CMD_SET_VOLUME_FACTOR, args)
    }

    private fun sendCustomCommand(action: String, args: Bundle) {
        mediaController?.sendCustomCommand(SessionCommand(action, Bundle.EMPTY), args)
    }

    private fun startProgressLoop() {
        if (progressJob?.isActive == true) return
        progressJob = scope.launch {
            while (isActive) {
                syncPositionNow()
                delay(65L)
            }
        }
    }

    private fun stopProgressLoop() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun syncPositionNow() {
        val ctrl = mediaController ?: return
        val pos = ctrl.currentPosition.coerceAtLeast(0L)
        val dur = ctrl.duration.takeIf { it > 0L } ?: _state.value.durationMs
        _state.update { it.copy(positionMs = pos, durationMs = dur) }
    }

    private fun Track.toMediaItem(resolved: ResolvedAudioStream? = null): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setGenre(genre)
            .setArtworkUri(artworkUri?.let(Uri::parse))
            .build()

        val targetUri = resolved?.schemeUri ?: uri
        val builder = MediaItem.Builder()
            .setMediaId(id)
            .setUri(Uri.parse(targetUri))
            .setMediaMetadata(metadata)

        if (resolved?.transport == StreamTransport.HLS) {
            builder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }

        return builder.build()
    }
}
