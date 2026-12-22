package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface AuraDao {

    // Favorites
    @Query("SELECT trackId FROM favorites ORDER BY addedAt DESC")
    fun observeFavoriteIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFavorite(entity: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE trackId = :trackId")
    suspend fun deleteFavorite(trackId: String)

    // Recently played
    @Query("SELECT * FROM recent_plays ORDER BY playedAt DESC LIMIT 30")
    fun observeRecentPlays(): Flow<List<RecentPlayEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecentPlay(entity: RecentPlayEntity)

    // Search history
    @Query("SELECT * FROM search_history ORDER BY searchedAt DESC LIMIT 12")
    fun observeSearchHistory(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSearchQuery(entity: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun deleteSearchQuery(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clearSearchHistory()

    // Playlists
    @Query("SELECT * FROM playlists ORDER BY isSystem DESC, createdAt DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlist_tracks ORDER BY playlistId ASC, position ASC")
    fun observeAllPlaylistTracks(): Flow<List<PlaylistTrackCrossRef>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(entity: PlaylistEntity)

    @Query("UPDATE playlists SET name = :name, description = :description WHERE id = :id")
    suspend fun updatePlaylistMeta(id: String, name: String, description: String)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylistById(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylistTrack(crossRef: PlaylistTrackCrossRef)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylistTracks(crossRefs: List<PlaylistTrackCrossRef>)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun deletePlaylistTrack(playlistId: String, trackId: String)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun clearPlaylistTracks(playlistId: String)

    @Transaction
    suspend fun replacePlaylistOrder(playlistId: String, orderedTrackIds: List<String>) {
        clearPlaylistTracks(playlistId)
        val rows = orderedTrackIds.mapIndexed { idx, trackId ->
            PlaylistTrackCrossRef(playlistId = playlistId, trackId = trackId, position = idx)
        }
        upsertPlaylistTracks(rows)
    }

    @Transaction
    suspend fun deletePlaylistWithTracks(playlistId: String) {
        clearPlaylistTracks(playlistId)
        deletePlaylistById(playlistId)
    }

    // Custom lyrics (imported .lrc / .txt or edited)
    @Query("SELECT * FROM custom_lyrics")
    fun observeAllCustomLyrics(): Flow<List<CustomLyricsEntity>>

    @Query("SELECT * FROM custom_lyrics WHERE trackId = :trackId")
    suspend fun getCustomLyrics(trackId: String): CustomLyricsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomLyrics(entity: CustomLyricsEntity)

    @Query("DELETE FROM custom_lyrics WHERE trackId = :trackId")
    suspend fun deleteCustomLyrics(trackId: String)

    // SAF imported tracks
    @Query("SELECT * FROM imported_tracks ORDER BY dateAdded DESC")
    fun observeImportedTracks(): Flow<List<ImportedTrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertImportedTrack(entity: ImportedTrackEntity)

    @Query("DELETE FROM imported_tracks WHERE id = :id")
    suspend fun deleteImportedTrack(id: String)

    // Cleanup legacy bundled offline demo songs and seeded playlists
    @Query("DELETE FROM playlist_tracks WHERE trackId IN (:trackIds)")
    suspend fun deletePlaylistRefsForTracks(trackIds: List<String>)

    @Query("DELETE FROM favorites WHERE trackId IN (:trackIds)")
    suspend fun deleteFavoritesForTracks(trackIds: List<String>)

    @Query("DELETE FROM recent_plays WHERE trackId IN (:trackIds)")
    suspend fun deleteRecentsForTracks(trackIds: List<String>)

    @Query("DELETE FROM custom_lyrics WHERE trackId IN (:trackIds)")
    suspend fun deleteCustomLyricsForTracks(trackIds: List<String>)

    @Query("DELETE FROM playlists WHERE id IN (:playlistIds)")
    suspend fun deletePlaylistsByIds(playlistIds: List<String>)

    @Query("DELETE FROM playlist_tracks WHERE playlistId IN (:playlistIds)")
    suspend fun deletePlaylistTracksByPlaylistIds(playlistIds: List<String>)
}
