package com.example.data.source

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.example.R
import com.example.data.model.AudioSourceType
import com.example.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class LocalMediaStoreSource(
    private val context: Context,
) : MusicSource {

    override val sourceType: AudioSourceType = AudioSourceType.MEDIA_STORE

    private val accentPairs = listOf(
        0xFF8B5CF6 to 0xFF22D3EE,
        0xFF60A5FA to 0xFFA78BFA,
        0xFF2DD4BF to 0xFF60A5FA,
        0xFFF472B6 to 0xFF8B5CF6,
    )

    private val fallbackDrawables = listOf(
        R.drawable.img_cover_midnight_1797876702280,
        R.drawable.img_cover_cyber_1797876700519,
        R.drawable.img_cover_velvet_1797876702722,
        R.drawable.img_cover_aurora_1797876704620,
    )

    override suspend fun loadTracks(): List<Track> = withContext(Dispatchers.IO) {
        val tracks = mutableListOf<Track>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.YEAR,
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 10000"
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        val albumArtBaseUri = Uri.parse("content://media/external/audio/albumart")

        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val yearCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: "Untitled Track"
                    val artist = cursor.getString(artistCol)
                        ?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown Artist"
                    val album = cursor.getString(albumCol)
                        ?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Local Audio"
                    val albumId = cursor.getLong(albumIdCol)
                    val duration = cursor.getLong(durationCol).coerceAtLeast(0L)
                    val dateAdded = cursor.getLong(dateAddedCol) * 1000L
                    val year = cursor.getInt(yearCol).takeIf { it > 1900 } ?: 2026

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        mediaId,
                    )
                    val artUri = ContentUris.withAppendedId(albumArtBaseUri, albumId)
                    val hash = kotlin.math.abs(albumId.toInt())
                    val (accentA, accentB) = accentPairs[hash % accentPairs.size]

                    tracks.add(
                        Track(
                            id = "ms_$mediaId",
                            title = title,
                            artist = artist,
                            album = album,
                            albumId = "ms_alb_$albumId",
                            durationMs = duration,
                            uri = contentUri.toString(),
                            artworkUri = artUri.toString(),
                            artworkRes = fallbackDrawables[hash % fallbackDrawables.size],
                            accentPrimary = accentA,
                            accentSecondary = accentB,
                            sourceType = AudioSourceType.MEDIA_STORE,
                            genre = "Local Library",
                            year = year,
                            sampleRateLabel = "Device Audio",
                            dateAdded = dateAdded,
                            hasSyncedLyrics = false,
                        ),
                    )
                }
            }
        }
        tracks
    }
}
