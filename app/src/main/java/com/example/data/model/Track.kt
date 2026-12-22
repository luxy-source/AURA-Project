package com.example.data.model

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

enum class AudioSourceType(val label: String) {
    BUNDLED("LYVORA Studio"),
    MEDIA_STORE("Device Library"),
    SAF_IMPORT("Imported File"),
    STREAMING("Streaming"),
}

enum class RepeatMode {
    OFF,
    ALL,
    ONE,
}

enum class AudioQuality(val label: String, val subtitle: String, val bitrateBadge: String) {
    BALANCED("Balanced", "160 kbps · Lower battery usage", "160k AAC"),
    HIGH("High Quality", "320 kbps · Crisp stereo clarity", "320k HQ"),
    LOSSLESS("Lossless Hi-Res", "24-bit · Uncompressed local audio", "24-BIT HI-RES"),
}

enum class ThemePreset(val label: String, val subtitle: String) {
    LIQUID_VIOLET("Midnight Rose", "Signature crimson glint & obsidian black"),
    OCEAN_CYAN("Slate Blue", "Restrained cool sapphire & graphite"),
    AURORA_GLOW("Silver Mist", "Minimalist monochrome platinum"),
    VELVET_ROSE("Warm Amber", "Soft analog gold & deep charcoal"),
}

enum class SleepTimerOption(val label: String, val durationMs: Long?) {
    OFF("Off", null),
    FIVE_MIN("5 min", 5 * 60_000L),
    FIFTEEN_MIN("15 min", 15 * 60_000L),
    THIRTY_MIN("30 min", 30 * 60_000L),
    FORTY_FIVE_MIN("45 min", 45 * 60_000L),
    ONE_HOUR("60 min", 60 * 60_000L),
    END_OF_TRACK("End of track", -1L),
}

enum class NavTab(val label: String) {
    HOME("Home"),
    SEARCH("Search"),
    LIBRARY("Library"),
    SETTINGS("Settings"),
}

enum class LibraryTab(val label: String) {
    FAVORITES("Favorites"),
    PLAYLISTS("Playlists"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    RECENT("Recent"),
    LOCAL("Local"),
}

@Immutable
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: String,
    val durationMs: Long,
    val uri: String,
    val artworkUri: String? = null,
    @DrawableRes val artworkRes: Int? = null,
    val accentPrimary: Long = 0xFF8B5CF6,
    val accentSecondary: Long = 0xFF22D3EE,
    val sourceType: AudioSourceType = AudioSourceType.BUNDLED,
    val genre: String = "Electronic",
    val year: Int = 2026,
    val sampleRateLabel: String = "44.1 kHz",
    val dateAdded: Long = 0L,
    val isFavorite: Boolean = false,
    val hasSyncedLyrics: Boolean = false,
) {
    val primaryColor: Color get() = Color(accentPrimary)
    val secondaryColor: Color get() = Color(accentSecondary)
}

@Immutable
data class Album(
    val id: String,
    val title: String,
    val artist: String,
    val year: Int,
    val tracks: List<Track>,
    val artworkUri: String? = null,
    @DrawableRes val artworkRes: Int? = null,
    val accentPrimary: Long = 0xFF8B5CF6,
    val accentSecondary: Long = 0xFF22D3EE,
) {
    val totalDurationMs: Long get() = tracks.sumOf { it.durationMs }
}

@Immutable
data class Artist(
    val id: String,
    val name: String,
    val tracks: List<Track>,
    val albumCount: Int,
    val artworkUri: String? = null,
    @DrawableRes val artworkRes: Int? = null,
    val accentPrimary: Long = 0xFF8B5CF6,
)

@Immutable
data class Playlist(
    val id: String,
    val name: String,
    val description: String,
    val trackIds: List<String>,
    val isSystem: Boolean = false,
    @DrawableRes val artworkRes: Int? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

@Immutable
data class LyricLine(
    val timestampMs: Long?, // null for static/unsynced lyrics
    val text: String,
    val isInstrumental: Boolean = false,
)

@Immutable
data class LyricsData(
    val trackId: String,
    val lines: List<LyricLine>,
    val isSynchronized: Boolean,
    val sourceLabel: String = "Embedded LRC",
    val rawText: String = "",
    val artistMeta: String? = null,
    val titleMeta: String? = null,
)

@Immutable
data class EqualizerBand(
    val index: Int,
    val centerFreqHz: Int,
    val label: String,
    val levelDb: Float, // -12f to +12f
)

@Immutable
data class EqualizerState(
    val isSupported: Boolean = false,
    val isEnabled: Boolean = true,
    val presetName: String = "Deep Glass",
    val bands: List<EqualizerBand> = defaultBands(),
    val bassBoostPercent: Float = 0.25f,
    val minDb: Float = -12f,
    val maxDb: Float = 12f,
) {
    companion object {
        val presets: Map<String, List<Float>> = linkedMapOf(
            "Flat" to listOf(0f, 0f, 0f, 0f, 0f),
            "Deep Glass" to listOf(3.5f, 1.5f, -0.5f, 2.5f, 4.0f),
            "Bass Boost" to listOf(6.0f, 4.0f, 0.0f, -1.0f, 0.5f),
            "Vocal" to listOf(-2.0f, 0.5f, 4.5f, 3.0f, 0.5f),
            "Electronic" to listOf(4.5f, 2.0f, -1.0f, 2.5f, 5.0f),
            "Acoustic" to listOf(2.0f, 1.0f, 2.5f, 3.0f, 1.5f),
        )

        fun defaultBands(levels: List<Float> = listOf(3.5f, 1.5f, -0.5f, 2.5f, 4.0f)): List<EqualizerBand> {
            val freqs = listOf(60 to "60Hz", 230 to "230Hz", 910 to "910Hz", 3600 to "3.6kHz", 14000 to "14kHz")
            return freqs.mapIndexed { idx, (hz, label) ->
                EqualizerBand(
                    index = idx,
                    centerFreqHz = hz,
                    label = label,
                    levelDb = levels.getOrElse(idx) { 0f },
                )
            }
        }
    }
}

@Immutable
data class StreamingProviderInfo(
    val id: String,
    val name: String,
    val protocol: String,
    val status: String,
    val isConnected: Boolean,
    val description: String,
)
