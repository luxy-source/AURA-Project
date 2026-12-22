package com.example.data.remote

import com.example.data.model.LyricsData
import com.example.data.model.Track
import com.example.data.remote.YouTubeMusicMapper.toDetail
import com.example.data.remote.YouTubeMusicMapper.toLyricsData
import com.example.data.remote.YouTubeMusicMapper.toRemoteCatalogItem
import com.example.data.remote.YouTubeMusicMapper.toRemoteHomeState
import com.example.data.remote.YouTubeMusicMapper.toStaticLyricsData
import com.metrolist.innertubex.pages.SearchFilter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

sealed interface UiResource<out T> {
    data object Idle : UiResource<Nothing>
    data object Loading : UiResource<Nothing>
    data class Success<T>(val data: T) : UiResource<T>
    data class Error(val message: String) : UiResource<Nothing>
}

enum class RemoteSearchTab(val label: String, val filter: SearchFilter) {
    SONGS("Songs", SearchFilter.SONGS),
    ALBUMS("Albums", SearchFilter.ALBUMS),
    ARTISTS("Artists", SearchFilter.ARTISTS),
    PLAYLISTS("Playlists", SearchFilter.FEATURED_PLAYLISTS),
}

/**
 * Clean repository orchestrating YouTube Music catalog fetches, search, metadata details,
 * lyrics fetching, and caching on top of InnerTubeX v0.14.0.
 */
class YouTubeMusicRepository(
    private val api: YouTubeMusicApiService,
    val streamResolver: AudioStreamResolver,
) {
    private val _homeState = MutableStateFlow<UiResource<RemoteHomeState>>(UiResource.Idle)
    val homeState: StateFlow<UiResource<RemoteHomeState>> = _homeState.asStateFlow()

    private val _searchState = MutableStateFlow<UiResource<List<RemoteCatalogItem>>>(UiResource.Idle)
    val searchState: StateFlow<UiResource<List<RemoteCatalogItem>>> = _searchState.asStateFlow()

    private val _albumDetailState = MutableStateFlow<UiResource<RemoteAlbumDetail>>(UiResource.Idle)
    val albumDetailState: StateFlow<UiResource<RemoteAlbumDetail>> = _albumDetailState.asStateFlow()

    private val _artistDetailState = MutableStateFlow<UiResource<RemoteArtistDetail>>(UiResource.Idle)
    val artistDetailState: StateFlow<UiResource<RemoteArtistDetail>> = _artistDetailState.asStateFlow()

    private val _playlistDetailState = MutableStateFlow<UiResource<RemotePlaylistDetail>>(UiResource.Idle)
    val playlistDetailState: StateFlow<UiResource<RemotePlaylistDetail>> = _playlistDetailState.asStateFlow()

    private val lyricsCache = ConcurrentHashMap<String, LyricsData>()
    private var lastSearchKey: String = ""

    suspend fun loadHome(params: String? = null, favoriteIds: Set<String> = emptySet()) {
        _homeState.value = UiResource.Loading
        runCatching {
            api.fetchHome(params).toRemoteHomeState(favoriteIds)
        }.onSuccess { data ->
            _homeState.value = if (data.sections.isEmpty()) {
                UiResource.Error("YouTube Music returned an empty homepage.")
            } else {
                UiResource.Success(data)
            }
        }.onFailure { err ->
            _homeState.value = UiResource.Error(friendlyNetworkError(err))
        }
    }

    suspend fun search(
        query: String,
        tab: RemoteSearchTab,
        favoriteIds: Set<String> = emptySet(),
    ) {
        val clean = query.trim()
        if (clean.isEmpty()) {
            lastSearchKey = ""
            _searchState.value = UiResource.Idle
            return
        }
        val key = "${tab.name}:$clean"
        lastSearchKey = key
        _searchState.value = UiResource.Loading

        runCatching {
            val page = api.search(clean, tab.filter)
            val primary = page.items.mapNotNull { it.toRemoteCatalogItem(favoriteIds) }
            // Also try community playlists if featured playlists came back empty
            if (primary.isEmpty() && tab == RemoteSearchTab.PLAYLISTS) {
                api.search(clean, SearchFilter.COMMUNITY_PLAYLISTS)
                    .items
                    .mapNotNull { it.toRemoteCatalogItem(favoriteIds) }
            } else {
                primary
            }
        }.onSuccess { items ->
            if (lastSearchKey == key) {
                _searchState.value = UiResource.Success(items)
            }
        }.onFailure { err ->
            if (lastSearchKey == key) {
                _searchState.value = UiResource.Error(friendlyNetworkError(err))
            }
        }
    }

    fun clearSearch() {
        lastSearchKey = ""
        _searchState.value = UiResource.Idle
    }

    suspend fun loadAlbumDetail(browseId: String, favoriteIds: Set<String> = emptySet()) {
        _albumDetailState.value = UiResource.Loading
        runCatching {
            api.fetchAlbum(browseId).toDetail(favoriteIds)
        }.onSuccess { detail ->
            _albumDetailState.value = UiResource.Success(detail)
        }.onFailure { err ->
            _albumDetailState.value = UiResource.Error(friendlyNetworkError(err))
        }
    }

    suspend fun loadArtistDetail(browseId: String, favoriteIds: Set<String> = emptySet()) {
        _artistDetailState.value = UiResource.Loading
        runCatching {
            api.fetchArtist(browseId).toDetail(favoriteIds)
        }.onSuccess { detail ->
            _artistDetailState.value = UiResource.Success(detail)
        }.onFailure { err ->
            _artistDetailState.value = UiResource.Error(friendlyNetworkError(err))
        }
    }

    suspend fun loadPlaylistDetail(browseId: String, favoriteIds: Set<String> = emptySet()) {
        _playlistDetailState.value = UiResource.Loading
        runCatching {
            api.fetchPlaylist(browseId).toDetail(favoriteIds)
        }.onSuccess { detail ->
            _playlistDetailState.value = UiResource.Success(detail)
        }.onFailure { err ->
            _playlistDetailState.value = UiResource.Error(friendlyNetworkError(err))
        }
    }

    fun clearAlbumDetail() { _albumDetailState.value = UiResource.Idle }
    fun clearArtistDetail() { _artistDetailState.value = UiResource.Idle }
    fun clearPlaylistDetail() { _playlistDetailState.value = UiResource.Idle }

    suspend fun fetchLyrics(videoId: String): LyricsData? {
        lyricsCache[videoId]?.let { return it }
        val synced = api.fetchSyncedLyrics(videoId)
        if (synced != null && synced.lines.isNotEmpty()) {
            val data = synced.toLyricsData(videoId)
            lyricsCache[videoId] = data
            return data
        }
        val plain = api.fetchPlainLyrics(videoId)
        if (plain != null && plain.text.isNotBlank()) {
            val data = plain.toStaticLyricsData(videoId)
            lyricsCache[videoId] = data
            return data
        }
        return null
    }

    suspend fun fetchRelatedTracks(videoId: String, favoriteIds: Set<String> = emptySet()): List<Track> {
        return runCatching {
            api.fetchWatchQueue(videoId).items.items.map {
                with(YouTubeMusicMapper) { it.toTrack(favoriteIds = favoriteIds) }
            }
        }.getOrDefault(emptyList())
    }

    private fun friendlyNetworkError(err: Throwable): String {
        val msg = err.localizedMessage?.trim().orEmpty()
        return when {
            msg.contains("Unable to resolve host", ignoreCase = true) ||
                msg.contains("No address associated", ignoreCase = true) ->
                "No internet connection. Showing offline library options."
            msg.contains("timeout", ignoreCase = true) ->
                "YouTube Music request timed out. Tap Retry."
            msg.isNotBlank() -> "YouTube Music error: $msg"
            else -> "Could not load YouTube Music right now. Tap Retry."
        }
    }
}
