package com.example.data.remote

import com.example.R
import com.example.data.model.AudioSourceType
import com.example.data.model.LyricLine
import com.example.data.model.LyricsData
import com.example.data.model.Track
import com.metrolist.innertubex.pages.AlbumItem
import com.metrolist.innertubex.pages.AlbumPage
import com.metrolist.innertubex.pages.ArtistItem
import com.metrolist.innertubex.pages.ArtistPage
import com.metrolist.innertubex.pages.BrowsePage
import com.metrolist.innertubex.pages.Lyrics
import com.metrolist.innertubex.pages.PlaylistItem
import com.metrolist.innertubex.pages.PlaylistPage
import com.metrolist.innertubex.pages.Section
import com.metrolist.innertubex.pages.SongItem
import com.metrolist.innertubex.pages.SyncedLyrics
import com.metrolist.innertubex.pages.YTItem
import kotlin.math.abs

sealed interface RemoteCatalogItem {
    val id: String
    val title: String
    val subtitle: String
    val thumbnailUrl: String?

    data class Song(val track: Track) : RemoteCatalogItem {
        override val id: String = track.id
        override val title: String = track.title
        override val subtitle: String = track.artist
        override val thumbnailUrl: String? = track.artworkUri
    }

    data class AlbumSummary(
        override val id: String,
        override val title: String,
        override val subtitle: String,
        override val thumbnailUrl: String?,
        val year: Int?,
        val playlistId: String?,
        val accentPrimary: Long,
        val accentSecondary: Long,
    ) : RemoteCatalogItem

    data class ArtistSummary(
        override val id: String,
        override val title: String,
        override val subtitle: String,
        override val thumbnailUrl: String?,
        val accentPrimary: Long,
    ) : RemoteCatalogItem

    data class PlaylistSummary(
        override val id: String,
        override val title: String,
        override val subtitle: String,
        override val thumbnailUrl: String?,
        val playlistId: String?,
        val accentPrimary: Long,
        val accentSecondary: Long,
    ) : RemoteCatalogItem
}

data class RemoteSection(
    val title: String,
    val items: List<RemoteCatalogItem>,
)

data class RemoteHomeState(
    val title: String,
    val chips: List<Pair<String, String?>>, // label to params
    val sections: List<RemoteSection>,
)

data class RemoteAlbumDetail(
    val id: String,
    val title: String,
    val artist: String,
    val year: Int?,
    val type: String?,
    val description: String?,
    val thumbnailUrl: String?,
    val tracks: List<Track>,
    val accentPrimary: Long,
    val accentSecondary: Long,
)

data class RemoteArtistDetail(
    val id: String,
    val name: String,
    val subscriberCountText: String?,
    val description: String?,
    val thumbnailUrl: String?,
    val topTracks: List<Track>,
    val sections: List<RemoteSection>,
    val accentPrimary: Long,
)

data class RemotePlaylistDetail(
    val id: String,
    val title: String,
    val author: String?,
    val countText: String?,
    val description: String?,
    val thumbnailUrl: String?,
    val tracks: List<Track>,
    val accentPrimary: Long,
    val accentSecondary: Long,
)

/**
 * Pure mapper converting InnerTubeX v0.14.0 parsed page models into Aura domain models.
 */
object YouTubeMusicMapper {

    private val accentPairs = listOf(
        0xFF8B5CF6 to 0xFF60A5FA,
        0xFF22D3EE to 0xFF8B5CF6,
        0xFFF472B6 to 0xFF8B5CF6,
        0xFF2DD4BF to 0xFF60A5FA,
        0xFFA78BFA to 0xFF22D3EE,
    )

    private val fallbackDrawables = listOf(
        R.drawable.img_cover_midnight_1797876702280,
        R.drawable.img_cover_cyber_1797876700519,
        R.drawable.img_cover_velvet_1797876702722,
        R.drawable.img_cover_aurora_1797876704620,
    )

    private fun paletteFor(id: String): Pair<Long, Long> =
        accentPairs[abs(id.hashCode()) % accentPairs.size]

    private fun fallbackResFor(id: String): Int =
        fallbackDrawables[abs(id.hashCode()) % fallbackDrawables.size]

    private fun cleanThumb(raw: String?): String? =
        com.example.ui.components.ArtworkUrlHelper.preferHighRes(raw, targetPx = 1080)

    fun SongItem.toTrack(
        fallbackAlbum: String = "YouTube Music",
        fallbackAlbumId: String = "yt_alb_single",
        fallbackThumb: String? = null,
        favoriteIds: Set<String> = emptySet(),
    ): Track {
        val (accentA, accentB) = paletteFor(id)
        val artistText = artists.joinToString(", ") { it.name }.ifBlank { "Unknown Artist" }
        val albumName = album?.name?.takeIf { it.isNotBlank() } ?: fallbackAlbum
        val albumBrowseId = album?.id?.takeIf { it.isNotBlank() } ?: fallbackAlbumId
        val duration = (durationSeconds ?: 0).toLong() * 1000L
        return Track(
            id = id,
            title = title,
            artist = artistText,
            album = albumName,
            albumId = albumBrowseId,
            durationMs = duration,
            uri = AudioStreamResolver.buildUri(id),
            artworkUri = cleanThumb(thumbnail) ?: cleanThumb(fallbackThumb),
            artworkRes = fallbackResFor(id),
            accentPrimary = accentA,
            accentSecondary = accentB,
            sourceType = AudioSourceType.STREAMING,
            genre = "YouTube Music",
            year = 2026,
            sampleRateLabel = "YT Music",
            dateAdded = System.currentTimeMillis(),
            isFavorite = favoriteIds.contains(id),
            hasSyncedLyrics = true,
        )
    }

    fun YTItem.toRemoteCatalogItem(favoriteIds: Set<String> = emptySet()): RemoteCatalogItem? = when (this) {
        is SongItem -> RemoteCatalogItem.Song(toTrack(favoriteIds = favoriteIds))
        is AlbumItem -> {
            val (a, b) = paletteFor(id)
            RemoteCatalogItem.AlbumSummary(
                id = id,
                title = title,
                subtitle = artists.joinToString(", ") { it.name }.ifBlank { "Album" },
                thumbnailUrl = cleanThumb(thumbnail),
                year = year,
                playlistId = playlistId,
                accentPrimary = a,
                accentSecondary = b,
            )
        }
        is ArtistItem -> {
            val (a, _) = paletteFor(id)
            RemoteCatalogItem.ArtistSummary(
                id = id,
                title = title,
                subtitle = subtitle?.takeIf { it.isNotBlank() } ?: "Artist",
                thumbnailUrl = cleanThumb(thumbnail),
                accentPrimary = a,
            )
        }
        is PlaylistItem -> {
            val (a, b) = paletteFor(id)
            RemoteCatalogItem.PlaylistSummary(
                id = id,
                title = title,
                subtitle = subtitle?.takeIf { it.isNotBlank() } ?: author?.name ?: "Playlist",
                thumbnailUrl = cleanThumb(thumbnail),
                playlistId = playlistId,
                accentPrimary = a,
                accentSecondary = b,
            )
        }
        else -> null
    }

    fun Section.toRemoteSection(favoriteIds: Set<String> = emptySet()): RemoteSection? {
        val mapped = items.mapNotNull { it.toRemoteCatalogItem(favoriteIds) }
        if (mapped.isEmpty()) return null
        return RemoteSection(
            title = title?.takeIf { it.isNotBlank() } ?: "Discover",
            items = mapped,
        )
    }

    fun BrowsePage.toRemoteHomeState(favoriteIds: Set<String> = emptySet()): RemoteHomeState {
        val chipList = chips.mapNotNull { chip ->
            val label = chip.title.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            label to chip.params
        }
        return RemoteHomeState(
            title = title?.takeIf { it.isNotBlank() } ?: "YouTube Music",
            chips = chipList,
            sections = sections.mapNotNull { it.toRemoteSection(favoriteIds) },
        )
    }

    fun AlbumPage.toDetail(favoriteIds: Set<String> = emptySet()): RemoteAlbumDetail {
        val (a, b) = paletteFor(album.id)
        val thumb = cleanThumb(album.thumbnail)
        val artistName = album.artists.joinToString(", ") { it.name }.ifBlank { "Artist" }
        return RemoteAlbumDetail(
            id = album.id,
            title = album.title,
            artist = artistName,
            year = album.year,
            type = type,
            description = description,
            thumbnailUrl = thumb,
            tracks = songs.map {
                it.toTrack(
                    fallbackAlbum = album.title,
                    fallbackAlbumId = album.id,
                    fallbackThumb = thumb,
                    favoriteIds = favoriteIds,
                )
            },
            accentPrimary = a,
            accentSecondary = b,
        )
    }

    fun ArtistPage.toDetail(favoriteIds: Set<String> = emptySet()): RemoteArtistDetail {
        val (a, _) = paletteFor(artist.id)
        val artistThumb = cleanThumb(artist.thumbnail)
        val topSongs = sections
            .flatMap { it.items }
            .filterIsInstance<SongItem>()
            .distinctBy { it.id }
            .map { it.toTrack(fallbackThumb = artistThumb, favoriteIds = favoriteIds) }
        return RemoteArtistDetail(
            id = artist.id,
            name = artist.title,
            subscriberCountText = subscriberCountText,
            description = description,
            thumbnailUrl = artistThumb,
            topTracks = topSongs,
            sections = sections.mapNotNull { it.toRemoteSection(favoriteIds) },
            accentPrimary = a,
        )
    }

    fun PlaylistPage.toDetail(favoriteIds: Set<String> = emptySet()): RemotePlaylistDetail {
        val (a, b) = paletteFor(playlist.id)
        val thumb = cleanThumb(playlist.thumbnail)
        val tracks = items.items.filterIsInstance<SongItem>().map {
            it.toTrack(
                fallbackAlbum = playlist.title,
                fallbackAlbumId = playlist.id,
                fallbackThumb = thumb,
                favoriteIds = favoriteIds,
            )
        }
        return RemotePlaylistDetail(
            id = playlist.id,
            title = playlist.title,
            author = playlist.author?.name,
            countText = countText,
            description = description,
            thumbnailUrl = thumb,
            tracks = tracks,
            accentPrimary = a,
            accentSecondary = b,
        )
    }

    fun SyncedLyrics.toLyricsData(trackId: String): LyricsData {
        val mappedLines = lines.map { line ->
            val trimmed = line.text.trim()
            LyricLine(
                timestampMs = line.startMillis.coerceAtLeast(0L),
                text = trimmed.ifEmpty { "♪  ♪  ♪" },
                isInstrumental = trimmed.isEmpty() || trimmed == "♪",
            )
        }
        val rawLrc = lines.joinToString("\n") { line ->
            val totalMs = line.startMillis.coerceAtLeast(0L)
            val min = totalMs / 60_000L
            val sec = (totalMs % 60_000L) / 1000L
            val cs = (totalMs % 1000L) / 10L
            String.format("[%02d:%02d.%02d]%s", min, sec, cs, line.text)
        }
        return LyricsData(
            trackId = trackId,
            lines = mappedLines,
            isSynchronized = mappedLines.isNotEmpty(),
            sourceLabel = "YouTube Music Synced",
            rawText = rawLrc,
        )
    }

    fun Lyrics.toStaticLyricsData(trackId: String): LyricsData {
        val lines = text.lines().map { raw ->
            val t = raw.trim()
            LyricLine(
                timestampMs = null,
                text = t,
                isInstrumental = t.isEmpty(),
            )
        }
        return LyricsData(
            trackId = trackId,
            lines = lines,
            isSynchronized = false,
            sourceLabel = "YouTube Music",
            rawText = text,
        )
    }
}
