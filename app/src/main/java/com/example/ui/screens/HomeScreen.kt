package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Album
import com.example.data.model.Artist
import com.example.data.model.AudioSourceType
import com.example.data.model.Playlist
import com.example.data.model.Track
import com.example.data.remote.RemoteCatalogItem
import com.example.data.remote.RemoteHomeState
import com.example.data.remote.UiResource
import com.example.ui.components.AnimatedWaveformBars
import com.example.ui.components.GlassIconButton
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassPill
import com.example.ui.components.TrackArtwork
import com.example.ui.components.formatDuration
import com.example.ui.theme.AuraTheme
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.ElevatedCharcoal
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VelvetRose
import com.example.ui.theme.VoidBlack
import java.util.Calendar

@Composable
fun HomeScreen(
    userName: String,
    remoteHomeState: UiResource<RemoteHomeState>,
    selectedHomeChipParams: String?,
    allTracks: List<Track>,
    recentTracks: List<Track>,
    albums: List<Album>,
    playlists: List<Playlist>,
    artists: List<Artist>,
    currentTrackId: String?,
    isPlaying: Boolean,
    bottomContentPadding: PaddingValues,
    onSelectHomeChip: (String?) -> Unit,
    onRetryRemoteHome: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onOpenRemoteAlbum: (String) -> Unit,
    onOpenRemoteArtist: (String) -> Unit,
    onOpenRemotePlaylist: (String) -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onOpenArtist: (Artist) -> Unit,
    onPlayPlaylist: (Playlist, Boolean) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onOpenLyricsForCurrent: () -> Unit,
    onImportAudio: () -> Unit,
) {
    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning"
            in 12..17 -> "Good afternoon"
            in 18..22 -> "Good evening"
            else -> "Late night"
        }
    }
    val heroTrack = recentTracks.firstOrNull()
        ?: (remoteHomeState as? UiResource.Success)?.data?.sections
            ?.flatMap { it.items }
            ?.filterIsInstance<RemoteCatalogItem.Song>()
            ?.firstOrNull()?.track
        ?: allTracks.firstOrNull()
    val accent = AuraTheme.glass.palette.primary

    LazyColumn(
        contentPadding = PaddingValues(
            top = 14.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(26.dp),
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("home_screen"),
    ) {
        // Editorial Greeting Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LYVORA",
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 2.6.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = accent,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "$greeting, $userName",
                        style = MaterialTheme.typography.displayMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row {
                    GlassIconButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = "Refresh YouTube Music home",
                        onClick = onRetryRemoteHome,
                        modifier = Modifier.testTag("home_refresh_button"),
                    )
                    GlassIconButton(
                        icon = Icons.Rounded.FolderOpen,
                        contentDescription = "Import local audio files",
                        onClick = onImportAudio,
                        modifier = Modifier.testTag("home_import_button"),
                    )
                }
            }
        }

        // Featured Spotlight Card
        if (heroTrack != null) {
            item {
                LiquidGlassCard(
                    onClick = { onPlayTrack(heroTrack, listOf(heroTrack) + allTracks.filter { it.id != heroTrack.id }) },
                    elevated = true,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .testTag("home_hero_card"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TrackArtwork(
                            track = heroTrack,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .size(98.dp)
                                .border(0.5.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp)),
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    heroTrack.sourceType == AudioSourceType.STREAMING -> "FEATURED STREAM"
                                    heroTrack.hasSyncedLyrics -> "SYNCED LYRICS"
                                    else -> "TOP PICK"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                                color = accent,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = heroTrack.title,
                                style = MaterialTheme.typography.headlineMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${heroTrack.artist} · ${heroTrack.album}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(
                                    onClick = { onPlayTrack(heroTrack, allTracks) },
                                    shape = CircleShape,
                                    color = TextPrimary,
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 15.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Rounded.PlayArrow,
                                            contentDescription = "Play",
                                            tint = VoidBlack,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("Play", style = MaterialTheme.typography.labelLarge, color = VoidBlack)
                                    }
                                }
                                Surface(
                                    onClick = onOpenLyricsForCurrent,
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.08f),
                                    border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.14f)),
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Rounded.Lyrics,
                                            contentDescription = "Lyrics",
                                            tint = TextPrimary,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text("Lyrics", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Quick Action Row
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    LiquidGlassPill(
                        text = "Shuffle Mix",
                        selected = true,
                        leadingIcon = Icons.Rounded.Shuffle,
                        onClick = {
                            val remoteSongs = (remoteHomeState as? UiResource.Success)?.data?.sections
                                ?.flatMap { it.items }
                                ?.filterIsInstance<RemoteCatalogItem.Song>()
                                ?.map { it.track }
                                .orEmpty()
                            val pool = (allTracks + remoteSongs).distinctBy { it.id }
                            if (pool.isNotEmpty()) {
                                val shuffled = pool.shuffled()
                                onPlayTrack(shuffled.first(), shuffled)
                            }
                        },
                    )
                }
                item {
                    LiquidGlassPill(
                        text = "Live Lyrics",
                        leadingIcon = Icons.Rounded.Lyrics,
                        onClick = onOpenLyricsForCurrent,
                    )
                }
                item {
                    LiquidGlassPill(
                        text = "Import Files",
                        leadingIcon = Icons.Rounded.FolderOpen,
                        onClick = onImportAudio,
                    )
                }
            }
        }

        // Recently Played
        if (recentTracks.isNotEmpty()) {
            item {
                SectionHeader(title = "Recently Played")
                Spacer(Modifier.height(12.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(recentTracks.take(8), key = { "rec_${it.id}" }) { track ->
                        HorizontalTrackCard(
                            track = track,
                            isActive = track.id == currentTrackId,
                            isPlaying = isPlaying && track.id == currentTrackId,
                            onClick = { onPlayTrack(track, recentTracks) },
                        )
                    }
                }
            }
        }

        // Live Discover / Recommended Section via InnerTubeX
        item {
            SectionHeader(
                title = "Discover",
                actionLabel = if (remoteHomeState is UiResource.Error) "Retry" else null,
                onAction = onRetryRemoteHome,
            )
        }

        when (remoteHomeState) {
            UiResource.Idle, UiResource.Loading -> {
                item {
                    LiquidGlassCard(
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 22.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            CircularProgressIndicator(
                                color = TextSecondary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                "Loading recommendations…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        }
                    }
                }
            }

            is UiResource.Error -> {
                item {
                    LiquidGlassCard(
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.CloudOff, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Catalog Unavailable", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Text(remoteHomeState.message, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                            TextButton(onClick = onRetryRemoteHome) {
                                Text("Retry", color = accent)
                            }
                        }
                    }
                }
            }

            is UiResource.Success -> {
                val home = remoteHomeState.data
                if (home.chips.isNotEmpty()) {
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            item {
                                LiquidGlassPill(
                                    text = "All",
                                    selected = selectedHomeChipParams == null,
                                    onClick = { onSelectHomeChip(null) },
                                )
                            }
                            items(home.chips.take(8), key = { "chip_${it.first}" }) { (label, params) ->
                                LiquidGlassPill(
                                    text = label,
                                    selected = selectedHomeChipParams == params && params != null,
                                    onClick = { onSelectHomeChip(params) },
                                )
                            }
                        }
                    }
                }

                items(home.sections.take(8), key = { "yt_sec_${it.title}" }) { section ->
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionHeader(title = section.title)
                        val sectionSongs = section.items.filterIsInstance<RemoteCatalogItem.Song>().map { it.track }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(section.items, key = { "${section.title}_${it.id}" }) { item ->
                                RemoteCatalogCard(
                                    item = item,
                                    onClick = {
                                        when (item) {
                                            is RemoteCatalogItem.Song -> onPlayTrack(item.track, sectionSongs.ifEmpty { listOf(item.track) })
                                            is RemoteCatalogItem.AlbumSummary -> onOpenRemoteAlbum(item.id)
                                            is RemoteCatalogItem.ArtistSummary -> onOpenRemoteArtist(item.id)
                                            is RemoteCatalogItem.PlaylistSummary -> onOpenRemotePlaylist(item.id)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Featured Albums
        if (albums.isNotEmpty()) {
            item {
                SectionHeader(title = "Albums")
                Spacer(Modifier.height(12.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(albums, key = { it.id }) { album ->
                        AlbumCard(album = album, onClick = { onOpenAlbum(album) })
                    }
                }
            }
        }

        // Featured Playlists
        if (playlists.isNotEmpty()) {
            item {
                SectionHeader(title = "Playlists")
                Spacer(Modifier.height(12.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(playlists, key = { it.id }) { playlist ->
                        LiquidGlassCard(
                            onClick = { onOpenPlaylist(playlist) },
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.width(204.dp),
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(ElevatedCharcoal)
                                            .border(0.6.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.QueueMusic,
                                            contentDescription = null,
                                            tint = accent,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                    IconButton(onClick = { onPlayPlaylist(playlist, false) }) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(TextPrimary),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                Icons.Rounded.PlayArrow,
                                                contentDescription = "Play ${playlist.name}",
                                                tint = VoidBlack,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(14.dp))
                                Text(
                                    playlist.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "${playlist.trackIds.size} tracks · ${playlist.description}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Artists in Library
        if (artists.isNotEmpty()) {
            item {
                SectionHeader(title = "Artists")
                Spacer(Modifier.height(12.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(artists, key = { it.id }) { artist ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(90.dp)
                                .clickable { onOpenArtist(artist) },
                        ) {
                            TrackArtwork(
                                track = artist.tracks.firstOrNull(),
                                shape = CircleShape,
                                modifier = Modifier
                                    .size(82.dp)
                                    .border(0.6.dp, Color.White.copy(alpha = 0.14f), CircleShape),
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                artist.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${artist.tracks.size} tracks",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextTertiary,
                            )
                        }
                    }
                }
            }
        }

        // Device & Imported Tracks
        if (allTracks.isNotEmpty()) {
            item { SectionHeader(title = "Your Tracks") }
            items(allTracks.sortedByDescending { it.dateAdded }.take(8), key = { "add_${it.id}" }) { track ->
                TrackRowItem(
                    track = track,
                    isActive = track.id == currentTrackId,
                    isPlaying = isPlaying && track.id == currentTrackId,
                    onClick = { onPlayTrack(track, allTracks) },
                    onToggleFavorite = { onToggleFavorite(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) },
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.headlineMedium,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (actionLabel != null && onAction != null) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = AuraTheme.glass.palette.primary,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable(onClick = onAction)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
fun HorizontalTrackCard(
    track: Track,
    isActive: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
) {
    val accent = AuraTheme.glass.palette.primary
    Column(
        modifier = Modifier
            .width(152.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            TrackArtwork(
                track = track,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(152.dp)
                    .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp)),
            )
            if (isActive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(CircleShape)
                        .background(Color(0xD909090B))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                ) {
                    AnimatedWaveformBars(isPlaying = isPlaying, color = accent)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            track.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (isActive) accent else TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            track.artist,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun AlbumCard(
    album: Album,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .width(164.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        TrackArtwork(
            track = album.tracks.firstOrNull(),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(164.dp)
                .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp)),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            album.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            "${album.artist} · ${album.year}",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun TrackRowItem(
    track: Track,
    isActive: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val accent = AuraTheme.glass.palette.primary
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isActive) DeepCharcoal else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(start = 6.dp, end = 0.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center) {
            TrackArtwork(
                track = track,
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier
                    .size(50.dp)
                    .border(0.5.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(9.dp)),
            )
            if (isActive) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color(0xA6000000)),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedWaveformBars(isPlaying = isPlaying, color = accent)
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                color = if (isActive) accent else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (track.hasSyncedLyrics) {
                    Icon(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = "Synchronized lyrics available",
                        tint = TextTertiary,
                        modifier = Modifier
                            .size(12.dp)
                            .padding(end = 3.dp),
                    )
                }
                val durationPart = if (track.durationMs > 0L) " · ${formatDuration(track.durationMs)}" else ""
                Text(
                    text = "${track.artist}$durationPart",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onAddToPlaylist != null) {
            IconButton(onClick = onAddToPlaylist) {
                Icon(
                    Icons.AutoMirrored.Rounded.PlaylistAdd,
                    contentDescription = "Add to playlist",
                    tint = TextTertiary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        IconButton(onClick = onToggleFavorite) {
            Icon(
                imageVector = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = "Toggle favorite",
                tint = if (track.isFavorite) VelvetRose else TextTertiary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
