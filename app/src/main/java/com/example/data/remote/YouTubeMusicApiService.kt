package com.example.data.remote

import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.pages.AlbumPage
import com.metrolist.innertubex.pages.ArtistPage
import com.metrolist.innertubex.pages.BrowsePage
import com.metrolist.innertubex.pages.Lyrics
import com.metrolist.innertubex.pages.PlaylistPage
import com.metrolist.innertubex.pages.SearchFilter
import com.metrolist.innertubex.pages.SearchPage
import com.metrolist.innertubex.pages.SyncedLyrics
import com.metrolist.innertubex.pages.WatchQueue
import com.metrolist.innertubex.pages.albumPage
import com.metrolist.innertubex.pages.artistPage
import com.metrolist.innertubex.pages.home
import com.metrolist.innertubex.pages.lyricsForVideo
import com.metrolist.innertubex.pages.playlistPage
import com.metrolist.innertubex.pages.searchPage
import com.metrolist.innertubex.pages.syncedLyricsForVideo
import com.metrolist.innertubex.pages.watchQueue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Dedicated API layer wrapping InnerTubeX v0.14.0's parsed YouTube Music page APIs.
 */
class YouTubeMusicApiService(
    private val innerTube: InnerTube,
) {
    suspend fun fetchHome(params: String? = null): BrowsePage = withContext(Dispatchers.IO) {
        innerTube.home(params)
    }

    suspend fun search(query: String, filter: SearchFilter): SearchPage = withContext(Dispatchers.IO) {
        innerTube.searchPage(query, filter)
    }

    suspend fun fetchAlbum(browseId: String): AlbumPage = withContext(Dispatchers.IO) {
        innerTube.albumPage(browseId)
            ?: throw IllegalStateException("Album details are currently unavailable on YouTube Music.")
    }

    suspend fun fetchArtist(browseId: String): ArtistPage = withContext(Dispatchers.IO) {
        innerTube.artistPage(browseId)
            ?: throw IllegalStateException("Artist profile is currently unavailable on YouTube Music.")
    }

    suspend fun fetchPlaylist(browseId: String): PlaylistPage = withContext(Dispatchers.IO) {
        innerTube.playlistPage(browseId)
            ?: throw IllegalStateException("Playlist details are currently unavailable on YouTube Music.")
    }

    suspend fun fetchWatchQueue(videoId: String): WatchQueue = withContext(Dispatchers.IO) {
        innerTube.watchQueue(videoId = videoId)
    }

    suspend fun fetchSyncedLyrics(videoId: String): SyncedLyrics? = withContext(Dispatchers.IO) {
        runCatching { innerTube.syncedLyricsForVideo(videoId) }.getOrNull()
    }

    suspend fun fetchPlainLyrics(videoId: String): Lyrics? = withContext(Dispatchers.IO) {
        runCatching { innerTube.lyricsForVideo(videoId) }.getOrNull()
    }
}
