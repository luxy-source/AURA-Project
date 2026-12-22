package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AuraApplication
import com.example.data.local.UserSettings
import com.example.data.model.Album
import com.example.data.model.Artist
import com.example.data.model.AudioQuality
import com.example.data.model.AudioSourceType
import com.example.data.model.EqualizerState
import com.example.data.model.LibraryTab
import com.example.data.model.LyricsData
import com.example.data.model.NavTab
import com.example.data.model.Playlist
import com.example.data.model.SleepTimerOption
import com.example.data.model.StreamingProviderInfo
import com.example.data.model.ThemePreset
import com.example.data.model.Track
import com.example.data.remote.ClientSelectionTelemetry
import com.example.data.remote.DiagnosticLogEntry
import com.example.data.remote.ExtractionDiagnosticsFormatter
import com.example.data.remote.ExtractionInitStatus
import com.example.data.remote.ExtractionTraceRecord
import com.example.data.remote.RemoteAlbumDetail
import com.example.data.remote.RemoteArtistDetail
import com.example.data.remote.RemoteCatalogItem
import com.example.data.remote.RemoteHomeState
import com.example.data.remote.RemotePlaylistDetail
import com.example.data.remote.RemoteSearchTab
import com.example.data.remote.SanitizedSessionStatus
import com.example.data.remote.SubsystemHealthStatus
import com.example.data.remote.UiResource
import com.example.data.remote.YouTubeAccountUiState
import com.example.data.source.DefaultStreamingProviders
import com.example.playback.PlaybackUiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class AuraViewModel(application: Application) : AndroidViewModel(application) {

    private val auraApp = application as AuraApplication
    private val repository = auraApp.repository
    private val ytRepository = auraApp.youTubeMusicRepository
    private val settingsStore = auraApp.settingsStore
    private val playerController = auraApp.playerController
    private val equalizerManager = auraApp.equalizerManager

    private val _selectedTab = MutableStateFlow(NavTab.HOME)
    val selectedTab: StateFlow<NavTab> = _selectedTab.asStateFlow()

    private val _selectedLibraryTab = MutableStateFlow(LibraryTab.FAVORITES)
    val selectedLibraryTab: StateFlow<LibraryTab> = _selectedLibraryTab.asStateFlow()

    private val _isPlayerExpanded = MutableStateFlow(false)
    val isPlayerExpanded: StateFlow<Boolean> = _isPlayerExpanded.asStateFlow()

    private val _showLyricsInPlayer = MutableStateFlow(false)
    val showLyricsInPlayer: StateFlow<Boolean> = _showLyricsInPlayer.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _remoteSearchTab = MutableStateFlow(RemoteSearchTab.SONGS)
    val remoteSearchTab: StateFlow<RemoteSearchTab> = _remoteSearchTab.asStateFlow()

    private val _selectedHomeChipParams = MutableStateFlow<String?>(null)
    val selectedHomeChipParams: StateFlow<String?> = _selectedHomeChipParams.asStateFlow()

    private val _selectedPlaylistId = MutableStateFlow<String?>(null)
    val selectedPlaylistId: StateFlow<String?> = _selectedPlaylistId.asStateFlow()

    private val _selectedAlbumId = MutableStateFlow<String?>(null)
    val selectedAlbumId: StateFlow<String?> = _selectedAlbumId.asStateFlow()

    private val _selectedArtistId = MutableStateFlow<String?>(null)
    val selectedArtistId: StateFlow<String?> = _selectedArtistId.asStateFlow()

    private val _audioPermissionGranted = MutableStateFlow(false)
    val audioPermissionGranted: StateFlow<Boolean> = _audioPermissionGranted.asStateFlow()

    private val _cacheSizeBytes = MutableStateFlow(0L)
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    private var searchDebounceJob: Job? = null

    val streamingProviders: List<StreamingProviderInfo> = DefaultStreamingProviders.availableAdapters

    // Remote InnerTubeX YouTube Music states
    val remoteHomeState: StateFlow<UiResource<RemoteHomeState>> = ytRepository.homeState
    val remoteSearchState: StateFlow<UiResource<List<RemoteCatalogItem>>> = ytRepository.searchState
    val remoteAlbumDetail: StateFlow<UiResource<RemoteAlbumDetail>> = ytRepository.albumDetailState
    val remoteArtistDetail: StateFlow<UiResource<RemoteArtistDetail>> = ytRepository.artistDetailState
    val remotePlaylistDetail: StateFlow<UiResource<RemotePlaylistDetail>> = ytRepository.playlistDetailState

    val extractionInitStatus: StateFlow<ExtractionInitStatus> =
        auraApp.innerTubeXClientProvider.initStatus
    val diagnosticLogs: StateFlow<List<DiagnosticLogEntry>> =
        auraApp.innerTubeXClientProvider.diagnosticLogs
    val extractionHistory: StateFlow<List<ExtractionTraceRecord>> =
        ytRepository.streamResolver.extractionHistory
    val audioResolutionHealth: StateFlow<SubsystemHealthStatus> =
        ytRepository.streamResolver.lastResolutionHealth
    val youtubeAccountState: StateFlow<YouTubeAccountUiState> =
        auraApp.youTubeAuthManager.accountState

    val settings: StateFlow<UserSettings> = settingsStore.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    val playbackState: StateFlow<PlaybackUiState> = playerController.state

    val equalizerState: StateFlow<EqualizerState> = equalizerManager.state

    val allTracks: StateFlow<List<Track>> = repository.allTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentTracks: StateFlow<List<Track>> = repository.recentTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<Playlist>> = repository.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val albums: StateFlow<List<Album>> = repository.albums
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val artists: StateFlow<List<Artist>> = repository.artists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val searchHistory: StateFlow<List<String>> = repository.searchHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isScanning: StateFlow<Boolean> = repository.isScanning
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /**
     * Resolves synchronized/static lyrics with priority:
     * 1) User custom/imported .lrc lyrics saved in Room
     * 2) Live YouTube Music synced/plain lyrics via InnerTubeX for streaming tracks
     */
    val currentLyrics: StateFlow<LyricsData?> = playbackState
        .map { it.currentTrack }
        .distinctUntilChanged { a, b -> a?.id == b?.id && a?.sourceType == b?.sourceType }
        .flatMapLatest { track ->
            if (track == null) {
                flowOf(null)
            } else {
                repository.observeLyricsForTrack(track.id).flatMapLatest { localOrCustom ->
                    if (localOrCustom != null || track.sourceType != AudioSourceType.STREAMING) {
                        flowOf(localOrCustom)
                    } else {
                        flow {
                            emit(null)
                            val remote = ytRepository.fetchLyrics(track.id)
                            emit(remote)
                        }
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val favoriteTracks: StateFlow<List<Track>> = allTracks
        .map { list -> list.filter { it.isFavorite } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val localTracks: StateFlow<List<Track>> = allTracks
        .map { list ->
            list.filter {
                it.sourceType == AudioSourceType.MEDIA_STORE || it.sourceType == AudioSourceType.SAF_IMPORT
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        playerController.connect()
        viewModelScope.launch {
            repository.initializeCatalog()
            refreshCacheSize()
        }
        viewModelScope.launch {
            loadRemoteHome()
        }
        viewModelScope.launch {
            settingsStore.settings.collect { s ->
                equalizerManager.applyPersistedState(
                    enabled = s.eqEnabled,
                    presetName = s.eqPresetName,
                    bandLevels = s.eqBandLevels,
                    bassBoostPercent = s.bassBoostPercent,
                )
                playerController.setSkipSilence(s.skipSilenceEnabled)
                ytRepository.streamResolver.setPreferredQuality(s.audioQuality)
            }
        }
        viewModelScope.launch {
            repository.allTracks.collect { tracks ->
                playerController.syncTrackMetadata(tracks)
                playerController.preloadQueueIfEmpty(tracks)
            }
        }
    }

    // Remote YouTube Music Catalog Actions
    fun loadRemoteHome(params: String? = _selectedHomeChipParams.value) {
        _selectedHomeChipParams.value = params
        viewModelScope.launch {
            val favs = repository.favoriteIds.first()
            ytRepository.loadHome(params = params, favoriteIds = favs)
        }
    }

    fun selectRemoteSearchTab(tab: RemoteSearchTab) {
        _remoteSearchTab.value = tab
        val q = _searchQuery.value.trim()
        if (q.isNotEmpty()) {
            performRemoteSearch(q, tab)
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        searchDebounceJob?.cancel()
        val clean = query.trim()
        if (clean.isEmpty()) {
            ytRepository.clearSearch()
            return
        }
        searchDebounceJob = viewModelScope.launch {
            delay(420L)
            val favs = repository.favoriteIds.first()
            ytRepository.search(clean, _remoteSearchTab.value, favs)
        }
    }

    fun submitSearchQuery(query: String) {
        val clean = query.trim()
        _searchQuery.value = clean
        searchDebounceJob?.cancel()
        if (clean.isEmpty()) {
            ytRepository.clearSearch()
            return
        }
        viewModelScope.launch { repository.saveSearchQuery(clean) }
        performRemoteSearch(clean, _remoteSearchTab.value)
    }

    private fun performRemoteSearch(query: String, tab: RemoteSearchTab) {
        viewModelScope.launch {
            val favs = repository.favoriteIds.first()
            ytRepository.search(query, tab, favs)
        }
    }

    fun retrySearch() {
        val clean = _searchQuery.value.trim()
        if (clean.isNotEmpty()) performRemoteSearch(clean, _remoteSearchTab.value)
    }

    fun openRemoteAlbum(browseId: String) {
        viewModelScope.launch {
            val favs = repository.favoriteIds.first()
            ytRepository.loadAlbumDetail(browseId, favs)
        }
    }

    fun openRemoteArtist(browseId: String) {
        viewModelScope.launch {
            val favs = repository.favoriteIds.first()
            ytRepository.loadArtistDetail(browseId, favs)
        }
    }

    fun openRemotePlaylist(browseId: String) {
        viewModelScope.launch {
            val favs = repository.favoriteIds.first()
            ytRepository.loadPlaylistDetail(browseId, favs)
        }
    }

    fun closeRemoteAlbum() = ytRepository.clearAlbumDetail()
    fun closeRemoteArtist() = ytRepository.clearArtistDetail()
    fun closeRemotePlaylist() = ytRepository.clearPlaylistDetail()

    // Navigation
    fun selectTab(tab: NavTab) { _selectedTab.value = tab }
    fun selectLibraryTab(tab: LibraryTab) { _selectedLibraryTab.value = tab }
    fun setPlayerExpanded(expanded: Boolean) { _isPlayerExpanded.value = expanded }
    fun setShowLyricsInPlayer(show: Boolean) { _showLyricsInPlayer.value = show }
    fun openPlaylistDetail(playlistId: String?) { _selectedPlaylistId.value = playlistId }
    fun openAlbumDetail(albumId: String?) { _selectedAlbumId.value = albumId }
    fun openArtistDetail(artistId: String?) { _selectedArtistId.value = artistId }

    fun deleteSearchHistoryItem(query: String) {
        viewModelScope.launch { repository.deleteSearchQuery(query) }
    }

    fun clearSearchHistory() {
        viewModelScope.launch { repository.clearSearchHistory() }
    }

    // Playback actions
    fun playTrack(track: Track, contextList: List<Track> = allTracks.value) {
        val queue = contextList.ifEmpty { listOf(track) }
        val index = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        playerController.playQueue(queue, index, shuffle = false)
    }

    fun playRemoteTrackWithRadio(track: Track, contextList: List<Track>) {
        val queue = contextList.ifEmpty { listOf(track) }
        val index = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        playerController.playQueue(queue, index, shuffle = false)
        // If playing a single YouTube Music song from search, also gently queue related watch radio
        if (track.sourceType == AudioSourceType.STREAMING && queue.size <= 1) {
            viewModelScope.launch {
                val favs = repository.favoriteIds.first()
                val related = ytRepository.fetchRelatedTracks(track.id, favs)
                    .filter { it.id != track.id }
                    .take(15)
                related.forEach { playerController.addToQueue(it) }
            }
        }
    }

    fun playPlaylist(playlist: Playlist, shuffle: Boolean = false) {
        val tracksById = allTracks.value.associateBy { it.id }
        val tracks = playlist.trackIds.mapNotNull { tracksById[it] }
        if (tracks.isEmpty()) {
            _toastMessage.tryEmit("Add songs to ${playlist.name} first")
            return
        }
        val startIdx = if (shuffle) tracks.indices.random() else 0
        playerController.playQueue(tracks, startIdx, shuffle = shuffle)
    }

    fun togglePlayPause() = playerController.togglePlayPause()
    fun seekTo(positionMs: Long) = playerController.seekTo(positionMs)
    fun seekToNext() = playerController.seekToNext()
    fun seekToPrevious() = playerController.seekToPrevious()
    fun toggleShuffle() = playerController.toggleShuffle()
    fun cycleRepeatMode() = playerController.cycleRepeatMode()
    fun jumpToQueueIndex(index: Int) = playerController.jumpToQueueIndex(index)

    fun addToQueue(track: Track) {
        playerController.addToQueue(track)
        _toastMessage.tryEmit("Added \"${track.title}\" to queue")
    }

    fun removeFromQueue(index: Int) = playerController.removeFromQueue(index)
    fun moveQueueItem(from: Int, to: Int) = playerController.moveQueueItem(from, to)
    fun retryCurrentTrack() = playerController.retryCurrentTrack()
    fun clearPlaybackError() = playerController.clearError()

    fun setSleepTimer(option: SleepTimerOption) {
        playerController.setSleepTimer(option)
        val msg = if (option == SleepTimerOption.OFF) "Sleep timer off" else "Sleep timer: ${option.label}"
        _toastMessage.tryEmit(msg)
    }

    // Favorites & Playlists
    fun toggleFavorite(track: Track) {
        val newFav = !track.isFavorite
        playerController.updateFavoriteFlag(track.id, newFav)
        viewModelScope.launch {
            repository.toggleFavorite(track.id, track.isFavorite)
            _toastMessage.tryEmit(if (newFav) "Saved to Favorites" else "Removed from Favorites")
        }
    }

    fun createPlaylist(name: String, description: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.createPlaylist(name, description)
            _toastMessage.tryEmit("Created playlist \"$name\"")
        }
    }

    fun renamePlaylist(playlistId: String, name: String, description: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.renamePlaylist(playlistId, name, description)
            _toastMessage.tryEmit("Playlist updated")
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            if (_selectedPlaylistId.value == playlistId) _selectedPlaylistId.value = null
            repository.deletePlaylist(playlistId)
            _toastMessage.tryEmit("Playlist deleted")
        }
    }

    fun addTrackToPlaylist(playlist: Playlist, trackId: String) {
        viewModelScope.launch {
            if (playlist.trackIds.contains(trackId)) {
                _toastMessage.tryEmit("Already in ${playlist.name}")
                return@launch
            }
            repository.addTrackToPlaylist(playlist.id, trackId, playlist.trackIds)
            _toastMessage.tryEmit("Added to ${playlist.name}")
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        viewModelScope.launch { repository.removeTrackFromPlaylist(playlistId, trackId) }
    }

    fun moveTrackInPlaylist(playlist: Playlist, fromIndex: Int, toIndex: Int) {
        val list = playlist.trackIds.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        viewModelScope.launch { repository.reorderPlaylistTracks(playlist.id, list) }
    }

    // Lyrics
    fun saveCustomLyrics(trackId: String, rawText: String) {
        viewModelScope.launch {
            val hasTags = rawText.contains(Regex("""\[\d{1,3}:\d{2}"""))
            repository.saveCustomLyrics(
                trackId = trackId,
                rawText = rawText,
                sourceLabel = if (hasTags) "Custom LRC" else "Static Lyrics",
            )
            _toastMessage.tryEmit(if (hasTags) "Synchronized LRC saved" else "Static lyrics saved")
        }
    }

    fun importLyricsFromUri(uri: Uri) {
        val track = playbackState.value.currentTrack ?: return
        viewModelScope.launch {
            val parsed = repository.importLyricsFile(track.id, uri)
            if (parsed != null) {
                _showLyricsInPlayer.value = true
                _toastMessage.tryEmit(
                    if (parsed.isSynchronized) "Imported ${parsed.lines.size} synced lyric lines"
                    else "Imported static lyrics",
                )
            } else {
                _toastMessage.tryEmit("Could not read lyrics file")
            }
        }
    }

    fun resetLyricsToDefault(trackId: String) {
        viewModelScope.launch {
            repository.clearCustomLyrics(trackId)
            _toastMessage.tryEmit("Reset lyrics to default")
        }
    }

    // MediaStore & SAF imports
    fun onAudioPermissionResult(granted: Boolean) {
        _audioPermissionGranted.value = granted
        if (granted) scanDeviceMusic()
    }

    fun scanDeviceMusic() {
        viewModelScope.launch {
            val count = repository.scanDeviceMediaStore()
            _toastMessage.tryEmit(
                if (count > 0) "Found $count audio tracks on device"
                else "No local audio files found in MediaStore",
            )
        }
    }

    fun importAudioUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val added = repository.importAudioUris(uris)
            if (added.isNotEmpty()) {
                _toastMessage.tryEmit("Imported ${added.size} audio file${if (added.size > 1) "s" else ""}")
                _selectedTab.value = NavTab.LIBRARY
                _selectedLibraryTab.value = LibraryTab.LOCAL
            }
        }
    }

    // Equalizer
    fun setEqEnabled(enabled: Boolean) {
        equalizerManager.setEnabled(enabled)
        viewModelScope.launch { settingsStore.setEqEnabled(enabled) }
    }

    fun setEqPreset(presetName: String) {
        equalizerManager.applyPreset(presetName)
        val levels = equalizerManager.state.value.bands.map { it.levelDb }
        viewModelScope.launch { settingsStore.setEqState(presetName, levels) }
    }

    fun setEqBandLevel(bandIndex: Int, levelDb: Float) {
        equalizerManager.setBandLevel(bandIndex, levelDb)
        val levels = equalizerManager.state.value.bands.map { it.levelDb }
        viewModelScope.launch { settingsStore.setEqState("Custom", levels) }
    }

    fun setBassBoost(percent: Float) {
        equalizerManager.setBassBoost(percent)
        viewModelScope.launch { settingsStore.setBassBoost(percent) }
    }

    // Settings
    fun setThemePreset(preset: ThemePreset) {
        viewModelScope.launch { settingsStore.setThemePreset(preset) }
    }

    fun setGlassIntensity(intensity: Float) {
        viewModelScope.launch { settingsStore.setGlassIntensity(intensity) }
    }

    fun setAudioQuality(quality: AudioQuality) {
        ytRepository.streamResolver.setPreferredQuality(quality)
        viewModelScope.launch {
            settingsStore.setAudioQuality(quality)
            _toastMessage.tryEmit("Audio preference: ${quality.label}")
        }
    }

    fun setGaplessEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setGaplessEnabled(enabled) }
    }

    fun setSkipSilenceEnabled(enabled: Boolean) {
        playerController.setSkipSilence(enabled)
        viewModelScope.launch { settingsStore.setSkipSilenceEnabled(enabled) }
    }

    fun setAutoplayEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAutoplayEnabled(enabled) }
    }

    fun setLyricsAutoScroll(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setLyricsAutoScroll(enabled) }
    }

    fun setUserName(name: String) {
        viewModelScope.launch { settingsStore.setUserName(name) }
    }

    fun refreshCacheSize() {
        _cacheSizeBytes.value = repository.getAppCacheSizeBytes()
    }

    fun clearStreamAndAppCache() {
        viewModelScope.launch {
            val clearedStreams = ytRepository.streamResolver.clearCache()
            repository.clearAppCache()
            refreshCacheSize()
            _toastMessage.tryEmit("Cleared stream cache ($clearedStreams entries) & temporary files")
        }
    }

    fun getSanitizedSessionStatus(): SanitizedSessionStatus =
        auraApp.innerTubeXClientProvider.getSanitizedSessionStatus()

    fun getLastClientSelectionTelemetry(): ClientSelectionTelemetry =
        auraApp.innerTubeXClientProvider.fallbackStrategy.lastTelemetry

    fun buildFullDiagnosticsReport(): String = ExtractionDiagnosticsFormatter.buildFullReport(
        initStatus = extractionInitStatus.value,
        sessionStatus = getSanitizedSessionStatus(),
        history = extractionHistory.value,
        logs = diagnosticLogs.value,
        clientSelection = getLastClientSelectionTelemetry(),
        audioResolutionHealth = audioResolutionHealth.value,
        playbackEngineHealth = playbackState.value.engineHealth,
        lastPlaybackErrorCode = playbackState.value.lastPlaybackErrorCode,
    )

    fun signInWithYouTubeCookies(
        cookieHeader: String,
        onVerified: () -> Unit = {},
    ) {
        viewModelScope.launch {
            val result = auraApp.youTubeAuthManager.signInWithCookies(cookieHeader)
            result.onSuccess { account ->
                _toastMessage.tryEmit("Signed in to ${account.displayName ?: "YouTube Music"}")
                onVerified()
                loadRemoteHome()
                if (playbackState.value.errorStage == "Authentication Required") {
                    playerController.retryCurrentTrack()
                }
            }.onFailure { err ->
                _toastMessage.tryEmit(err.message ?: "YouTube sign-in verification failed")
            }
        }
    }

    fun signOutYouTube() {
        viewModelScope.launch {
            auraApp.youTubeAuthManager.signOut()
            _toastMessage.tryEmit("Signed out of YouTube Music (Anonymous mode)")
            loadRemoteHome()
        }
    }

    fun clearDiagnostics() {
        auraApp.innerTubeXClientProvider.clearDiagnosticLogs()
        ytRepository.streamResolver.clearDiagnostics()
        _toastMessage.tryEmit("Cleared diagnostic logs & trace history")
    }

    fun showToast(message: String) {
        _toastMessage.tryEmit(message)
    }
}
