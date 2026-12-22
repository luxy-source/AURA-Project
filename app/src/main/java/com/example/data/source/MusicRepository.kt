package com.example.data.source

import android.content.Context
import android.net.Uri
import com.example.R
import com.example.data.local.AuraDao
import com.example.data.local.CustomLyricsEntity
import com.example.data.local.FavoriteEntity
import com.example.data.local.ImportedTrackEntity
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistTrackCrossRef
import com.example.data.local.RecentPlayEntity
import com.example.data.local.SearchHistoryEntity
import com.example.data.lyrics.LrcParser
import com.example.data.model.Album
import com.example.data.model.Artist
import com.example.data.model.AudioSourceType
import com.example.data.model.LyricsData
import com.example.data.model.Playlist
import com.example.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class MusicRepository(
    private val context: Context,
    private val dao: AuraDao,
) {
    private val mediaStoreSource = LocalMediaStoreSource(context)
    private val safImportSource = SafImportSource(context)

    private val mediaStoreTracks = MutableStateFlow<List<Track>>(emptyList())
    private val _isScanning = MutableStateFlow(false)
    val isScanning: Flow<Boolean> = _isScanning

    val favoriteIds: Flow<Set<String>> = dao.observeFavoriteIds().map { it.toSet() }
    val searchHistory: Flow<List<String>> = dao.observeSearchHistory().map { list -> list.map { it.query } }

    private val customLyricsMap: Flow<Map<String, CustomLyricsEntity>> =
        dao.observeAllCustomLyrics().map { list -> list.associateBy { it.trackId } }

    val allTracks: Flow<List<Track>> = combine(
        mediaStoreTracks,
        dao.observeImportedTracks(),
        favoriteIds,
        customLyricsMap,
    ) { local, imported, favs, customLyrics ->
        val importedMapped = imported.map { it.toTrack() }
        (importedMapped + local).map { track ->
            val custom = customLyrics[track.id]
            val synced = if (custom != null) {
                LrcParser.parse(track.id, custom.rawText, custom.sourceLabel).isSynchronized
            } else {
                track.hasSyncedLyrics
            }
            track.copy(
                isFavorite = favs.contains(track.id),
                hasSyncedLyrics = synced,
            )
        }
    }

    val recentTracks: Flow<List<Track>> = combine(
        dao.observeRecentPlays(),
        allTracks,
    ) { recents, tracks ->
        val byId = tracks.associateBy { it.id }
        recents.mapNotNull { byId[it.trackId] }
    }

    val playlists: Flow<List<Playlist>> = combine(
        dao.observePlaylists(),
        dao.observeAllPlaylistTracks(),
    ) { entities, crossRefs ->
        val grouped = crossRefs.groupBy { it.playlistId }
        entities.map { entity ->
            Playlist(
                id = entity.id,
                name = entity.name,
                description = entity.description,
                trackIds = grouped[entity.id]?.sortedBy { it.position }?.map { it.trackId } ?: emptyList(),
                isSystem = entity.isSystem,
                artworkRes = artworkResFromName(entity.artworkResName),
                createdAt = entity.createdAt,
            )
        }
    }

    val albums: Flow<List<Album>> = allTracks.map { tracks ->
        tracks.groupBy { it.albumId }.values.map { albumTracks ->
            val first = albumTracks.first()
            Album(
                id = first.albumId,
                title = first.album,
                artist = first.artist,
                year = first.year,
                tracks = albumTracks,
                artworkUri = first.artworkUri,
                artworkRes = first.artworkRes,
                accentPrimary = first.accentPrimary,
                accentSecondary = first.accentSecondary,
            )
        }.sortedByDescending { it.year }
    }

    val artists: Flow<List<Artist>> = allTracks.map { tracks ->
        tracks.groupBy { it.artist }.values.map { artistTracks ->
            val first = artistTracks.first()
            Artist(
                id = "art_${first.artist.lowercase().replace(" ", "_")}",
                name = first.artist,
                tracks = artistTracks,
                albumCount = artistTracks.map { it.albumId }.distinct().size,
                artworkUri = first.artworkUri,
                artworkRes = first.artworkRes,
                accentPrimary = first.accentPrimary,
            )
        }.sortedByDescending { it.tracks.size }
    }

    /**
     * Purges any previously bundled offline demo songs (aura_01..aura_06), their seeded
     * playlists, and any cached generated audio directory left over from older app versions.
     */
    suspend fun initializeCatalog() = withContext(Dispatchers.IO) {
        val legacyTrackIds = listOf("aura_01", "aura_02", "aura_03", "aura_04", "aura_05", "aura_06")
        val legacyPlaylistIds = listOf("pl_midnight_glass", "pl_neon_flow", "pl_velvet_chill")
        runCatching {
            dao.deletePlaylistRefsForTracks(legacyTrackIds)
            dao.deleteFavoritesForTracks(legacyTrackIds)
            dao.deleteRecentsForTracks(legacyTrackIds)
            dao.deleteCustomLyricsForTracks(legacyTrackIds)
            dao.deletePlaylistTracksByPlaylistIds(legacyPlaylistIds)
            dao.deletePlaylistsByIds(legacyPlaylistIds)
        }
        runCatching {
            File(context.cacheDir, "sample_audio").takeIf { it.exists() }?.deleteRecursively()
            File(context.filesDir, "sample_audio").takeIf { it.exists() }?.deleteRecursively()
        }
    }

    suspend fun scanDeviceMediaStore(): Int {
        _isScanning.value = true
        return try {
            val found = mediaStoreSource.loadTracks()
            mediaStoreTracks.value = found
            found.size
        } finally {
            _isScanning.value = false
        }
    }

    suspend fun importAudioUris(uris: List<Uri>): List<Track> {
        val added = mutableListOf<Track>()
        for (uri in uris) {
            val entity = safImportSource.importUri(uri)
            dao.upsertImportedTrack(entity)
            added.add(entity.toTrack())
        }
        return added
    }

    suspend fun toggleFavorite(trackId: String, currentlyFavorite: Boolean) {
        if (currentlyFavorite) {
            dao.deleteFavorite(trackId)
        } else {
            dao.insertFavorite(FavoriteEntity(trackId = trackId))
        }
    }

    suspend fun recordRecentPlay(trackId: String) {
        dao.upsertRecentPlay(RecentPlayEntity(trackId = trackId, playedAt = System.currentTimeMillis()))
    }

    suspend fun saveSearchQuery(query: String) {
        val clean = query.trim()
        if (clean.length < 2) return
        dao.upsertSearchQuery(SearchHistoryEntity(query = clean, searchedAt = System.currentTimeMillis()))
    }

    suspend fun deleteSearchQuery(query: String) = dao.deleteSearchQuery(query)

    suspend fun clearSearchHistory() = dao.clearSearchHistory()

    // Playlists
    suspend fun createPlaylist(name: String, description: String): String {
        val id = "pl_${UUID.randomUUID().toString().take(8)}"
        dao.upsertPlaylist(
            PlaylistEntity(
                id = id,
                name = name.trim(),
                description = description.trim().ifEmpty { "Personal collection" },
                isSystem = false,
                artworkResName = listOf("midnight", "cyber", "velvet", "aurora").random(),
                createdAt = System.currentTimeMillis(),
            ),
        )
        return id
    }

    suspend fun renamePlaylist(playlistId: String, newName: String, newDescription: String) {
        dao.updatePlaylistMeta(playlistId, newName.trim(), newDescription.trim())
    }

    suspend fun deletePlaylist(playlistId: String) {
        dao.deletePlaylistWithTracks(playlistId)
    }

    suspend fun addTrackToPlaylist(playlistId: String, trackId: String, currentTrackIds: List<String>) {
        if (currentTrackIds.contains(trackId)) return
        dao.upsertPlaylistTrack(
            PlaylistTrackCrossRef(
                playlistId = playlistId,
                trackId = trackId,
                position = currentTrackIds.size,
            ),
        )
    }

    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        dao.deletePlaylistTrack(playlistId, trackId)
    }

    suspend fun reorderPlaylistTracks(playlistId: String, newOrder: List<String>) {
        dao.replacePlaylistOrder(playlistId, newOrder)
    }

    // Lyrics
    fun observeLyricsForTrack(trackId: String): Flow<LyricsData?> =
        customLyricsMap.map { map ->
            val custom = map[trackId]
            if (custom != null) {
                LrcParser.parse(trackId, custom.rawText, custom.sourceLabel)
            } else {
                null
            }
        }

    suspend fun saveCustomLyrics(trackId: String, rawText: String, sourceLabel: String = "Custom LRC") {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            dao.deleteCustomLyrics(trackId)
        } else {
            dao.upsertCustomLyrics(
                CustomLyricsEntity(
                    trackId = trackId,
                    rawText = trimmed,
                    sourceLabel = sourceLabel,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    suspend fun importLyricsFile(trackId: String, uri: Uri): LyricsData? {
        val text = safImportSource.readTextFromUri(uri) ?: return null
        val parsed = LrcParser.parse(trackId, text, "Imported LRC")
        saveCustomLyrics(
            trackId = trackId,
            rawText = text,
            sourceLabel = if (parsed.isSynchronized) "Imported LRC" else "Imported Text",
        )
        return parsed
    }

    suspend fun clearCustomLyrics(trackId: String) {
        dao.deleteCustomLyrics(trackId)
    }

    fun getAppCacheSizeBytes(): Long = runCatching {
        context.cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }.getOrDefault(0L)

    suspend fun clearAppCache(): Long = withContext(Dispatchers.IO) {
        var freed = 0L
        runCatching {
            context.cacheDir.listFiles()?.forEach { entry ->
                freed += entry.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                entry.deleteRecursively()
            }
        }
        freed
    }

    private fun ImportedTrackEntity.toTrack(): Track {
        val hash = kotlin.math.abs(id.hashCode())
        val covers = listOf(
            R.drawable.img_cover_aurora_1797876704620,
            R.drawable.img_cover_midnight_1797876702280,
            R.drawable.img_cover_velvet_1797876702722,
            R.drawable.img_cover_cyber_1797876700519,
        )
        val palettes = listOf(
            0xFF2DD4BF to 0xFF60A5FA,
            0xFF8B5CF6 to 0xFF60A5FA,
            0xFFF472B6 to 0xFF8B5CF6,
            0xFF22D3EE to 0xFF8B5CF6,
        )
        val (a, b) = palettes[hash % palettes.size]
        return Track(
            id = id,
            title = title,
            artist = artist,
            album = album,
            albumId = "saf_alb_${album.lowercase().replace(" ", "_")}",
            durationMs = durationMs,
            uri = uri,
            artworkRes = covers[hash % covers.size],
            accentPrimary = a,
            accentSecondary = b,
            sourceType = AudioSourceType.SAF_IMPORT,
            genre = "Imported",
            year = 2026,
            sampleRateLabel = "SAF Audio",
            dateAdded = dateAdded,
        )
    }

    private fun artworkResFromName(name: String?): Int = when (name) {
        "cyber" -> R.drawable.img_cover_cyber_1797876700519
        "velvet" -> R.drawable.img_cover_velvet_1797876702722
        "aurora" -> R.drawable.img_cover_aurora_1797876704620
        else -> R.drawable.img_cover_midnight_1797876702280
    }
}
