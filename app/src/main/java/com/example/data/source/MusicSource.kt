package com.example.data.source

import com.example.data.model.AudioSourceType
import com.example.data.model.StreamingProviderInfo
import com.example.data.model.Track

interface MusicSource {
    val sourceType: AudioSourceType
    suspend fun loadTracks(): List<Track>
}

interface StreamingServiceProvider {
    val info: StreamingProviderInfo
    suspend fun isAuthorized(): Boolean
    suspend fun search(query: String): List<Track>
    suspend fun resolveStreamUri(trackId: String): String?
}

object DefaultStreamingProviders {
    val availableAdapters: List<StreamingProviderInfo> = listOf(
        StreamingProviderInfo(
            id = "innertubex_ytm",
            name = "YouTube Music",
            protocol = "InnerTubeX v0.14.0",
            status = "Active · Catalog, Lyrics & Playback",
            isConnected = true,
            description = "Live homepage, search (songs/albums/artists/playlists), album & artist pages, synced lyrics, and Media3 stream playback.",
        ),
        StreamingProviderInfo(
            id = "local_mediastore",
            name = "Local Device & SAF",
            protocol = "MediaStore / OpenDocument",
            status = "Active · Offline Library",
            isConnected = true,
            description = "Play MP3, FLAC, WAV, and M4A audio stored locally on your device alongside YouTube Music.",
        ),
        StreamingProviderInfo(
            id = "subsonic_adapter",
            name = "Personal Media Server",
            protocol = "OpenSubsonic / Navidrome API",
            status = "Adapter Ready · Optional",
            isConnected = false,
            description = "Modular extension slot for self-hosted authenticated audio servers.",
        ),
    )
}
