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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import com.example.ui.components.CollapsingGlassHeader
import com.example.ui.components.GlassIconButton
import com.example.ui.components.GlassSectionDivider
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassPill
import com.example.ui.components.LyvoraTrackRow
import com.example.ui.components.SectionHeader
import com.example.ui.components.SkeletonHomeSection
import com.example.ui.components.TrackArtwork
import com.example.ui.theme.AuraTheme
import com.example.ui.theme.GlassHairline
import com.example.ui.theme.LyvoraShapes
import com.example.ui.theme.LyvoraSpacing
import com.example.ui.theme.LyvoraTextStyles
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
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
    val listState = rememberLazyListState()
    val headerCollapse by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / 180f).coerceIn(0f, 1f)
        }
    }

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

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                top = 66.dp,
                bottom = bottomContentPadding.calculateBottomPadding() + 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(LyvoraSpacing.sectionGap),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .testTag("home_screen"),
        ) {
            // Editorial Greeting
            item(key = "home_greeting", contentType = "greeting") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = LyvoraSpacing.screenHorizontal),
                ) {
                    Text(
                        text = "LYVORA",
                        style = LyvoraTextStyles.eyebrow.copy(letterSpacing = 2.8.sp),
                        color = TextSecondary,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "$greeting, $userName",
                        style = MaterialTheme.typography.displayLarge,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Spotlight Card
            if (heroTrack != null) {
                item(key = "home_hero", contentType = "hero") {
                    LiquidGlassCard(
                        onClick = {
                            onPlayTrack(heroTrack, listOf(heroTrack) + allTracks.filter { it.id != heroTrack.id })
                        },
                        elevated = true,
                        shape = LyvoraShapes.cardLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = LyvoraSpacing.screenHorizontal)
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
                                shape = LyvoraShapes.artworkCard,
                                targetSize = 112.dp,
                                showBorder = true,
                                modifier = Modifier.size(104.dp),
                            )
                            Spacer(Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when {
                                        heroTrack.sourceType == AudioSourceType.STREAMING -> "CONTINUE LISTENING"
                                        heroTrack.hasSyncedLyrics -> "SYNCED LYRICS"
                                        else -> "FEATURED"
                                    },
                                    style = LyvoraTextStyles.eyebrow,
                                    color = TextSecondary,
                                )
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    text = heroTrack.title,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "${heroTrack.artist} · ${heroTrack.album}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(14.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    LiquidGlassButton(
                                        text = "Play",
                                        primary = true,
                                        leadingIcon = Icons.Rounded.PlayArrow,
                                        onClick = { onPlayTrack(heroTrack, allTracks.ifEmpty { listOf(heroTrack) }) },
                                    )
                                    LiquidGlassButton(
                                        text = "Lyrics",
                                        leadingIcon = Icons.Rounded.Lyrics,
                                        onClick = onOpenLyricsForCurrent,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Quick Actions Row
            item(key = "home_actions", contentType = "pills") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = LyvoraSpacing.screenHorizontal),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "pill_shuffle") {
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
                    item(key = "pill_lyrics") {
                        LiquidGlassPill(
                            text = "Live Lyrics",
                            leadingIcon = Icons.Rounded.Lyrics,
                            onClick = onOpenLyricsForCurrent,
                        )
                    }
                    item(key = "pill_import") {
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
                item(key = "home_recent", contentType = "shelf") {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        SectionHeader(title = "Recently Played")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = LyvoraSpacing.screenHorizontal),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(
                                items = recentTracks.take(10),
                                key = { "rec_${it.id}" },
                                contentType = { "track_card" },
                            ) { track ->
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
            }

            // Subtle separator before Discover
            item(key = "home_div_discover", contentType = "divider") {
                GlassSectionDivider()
            }

            // Discover / Recommended Section via InnerTubeX
            item(key = "home_discover_header", contentType = "header") {
                SectionHeader(
                    title = "Discover",
                    actionLabel = if (remoteHomeState is UiResource.Error) "Retry" else null,
                    onAction = onRetryRemoteHome,
                )
            }

            when (remoteHomeState) {
                UiResource.Idle, UiResource.Loading -> {
                    item(key = "home_skel_1", contentType = "skeleton") {
                        SkeletonHomeSection()
                    }
                    item(key = "home_skel_2", contentType = "skeleton") {
                        SkeletonHomeSection()
                    }
                }

                is UiResource.Error -> {
                    item(key = "home_err", contentType = "error") {
                        LiquidGlassCard(
                            shape = LyvoraShapes.card,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = LyvoraSpacing.screenHorizontal),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.CloudOff, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Catalog Unavailable", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                    Text(remoteHomeState.message, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                }
                                Spacer(Modifier.width(8.dp))
                                LiquidGlassButton(text = "Retry", onClick = onRetryRemoteHome)
                            }
                        }
                    }
                }

                is UiResource.Success -> {
                    val home = remoteHomeState.data
                    if (home.chips.isNotEmpty()) {
                        item(key = "home_chips", contentType = "chips") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = LyvoraSpacing.screenHorizontal),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                item(key = "chip_all") {
                                    LiquidGlassPill(
                                        text = "All",
                                        selected = selectedHomeChipParams == null,
                                        onClick = { onSelectHomeChip(null) },
                                    )
                                }
                                items(
                                    items = home.chips.take(10),
                                    key = { "chip_${it.first}" },
                                ) { (label, params) ->
                                    LiquidGlassPill(
                                        text = label,
                                        selected = selectedHomeChipParams == params && params != null,
                                        onClick = { onSelectHomeChip(params) },
                                    )
                                }
                            }
                        }
                    }

                    items(
                        items = home.sections.take(8),
                        key = { "yt_sec_${it.title}" },
                        contentType = { "remote_shelf" },
                    ) { section ->
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            SectionHeader(title = section.title)
                            val sectionSongs = section.items
                                .filterIsInstance<RemoteCatalogItem.Song>()
                                .map { it.track }
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = LyvoraSpacing.screenHorizontal),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                items(
                                    items = section.items,
                                    key = { "${section.title}_${it.id}" },
                                    contentType = { it::class.simpleName ?: "item" },
                                ) { item ->
                                    RemoteCatalogCard(
                                        item = item,
                                        onClick = {
                                            when (item) {
                                                is RemoteCatalogItem.Song -> onPlayTrack(
                                                    item.track,
                                                    sectionSongs.ifEmpty { listOf(item.track) },
                                                )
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

            // Albums
            if (albums.isNotEmpty()) {
                item(key = "home_div_albums", contentType = "divider") { GlassSectionDivider() }
                item(key = "home_albums", contentType = "shelf") {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        SectionHeader(title = "Albums")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = LyvoraSpacing.screenHorizontal),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(albums, key = { it.id }, contentType = { "album_card" }) { album ->
                                AlbumCard(album = album, onClick = { onOpenAlbum(album) })
                            }
                        }
                    }
                }
            }

            // Playlists
            if (playlists.isNotEmpty()) {
                item(key = "home_div_playlists", contentType = "divider") { GlassSectionDivider() }
                item(key = "home_playlists", contentType = "shelf") {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        SectionHeader(title = "Playlists")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = LyvoraSpacing.screenHorizontal),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(playlists, key = { it.id }, contentType = { "playlist_card" }) { playlist ->
                                val firstTrack = allTracks.firstOrNull { it.id == playlist.trackIds.firstOrNull() }
                                LiquidGlassCard(
                                    onClick = { onOpenPlaylist(playlist) },
                                    shape = LyvoraShapes.card,
                                    modifier = Modifier.width(204.dp),
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            if (firstTrack != null) {
                                                TrackArtwork(
                                                    track = firstTrack,
                                                    shape = LyvoraShapes.artworkMedium,
                                                    targetSize = 96.dp,
                                                    showBorder = true,
                                                    modifier = Modifier.size(48.dp),
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .clip(LyvoraShapes.artworkMedium)
                                                        .background(Color.White.copy(alpha = 0.06f))
                                                        .border(0.6.dp, GlassHairline, LyvoraShapes.artworkMedium),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(
                                                        Icons.AutoMirrored.Rounded.QueueMusic,
                                                        contentDescription = null,
                                                        tint = TextSecondary,
                                                        modifier = Modifier.size(22.dp),
                                                    )
                                                }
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
                                                        tint = ObsidianBlack,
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
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Artists
            if (artists.isNotEmpty()) {
                item(key = "home_div_artists", contentType = "divider") { GlassSectionDivider() }
                item(key = "home_artists", contentType = "shelf") {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        SectionHeader(title = "Artists")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = LyvoraSpacing.screenHorizontal),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            items(artists, key = { it.id }, contentType = { "artist_card" }) { artist ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .width(92.dp)
                                        .clickable { onOpenArtist(artist) },
                                ) {
                                    TrackArtwork(
                                        track = artist.tracks.firstOrNull(),
                                        shape = CircleShape,
                                        targetSize = 112.dp,
                                        showBorder = true,
                                        modifier = Modifier.size(84.dp),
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
                                        color = TextMuted,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Your Tracks
            if (allTracks.isNotEmpty()) {
                item(key = "home_div_tracks", contentType = "divider") { GlassSectionDivider() }
                item(key = "home_tracks_hdr", contentType = "header") {
                    SectionHeader(title = "Your Tracks")
                }
                val topLocal = allTracks.sortedByDescending { it.dateAdded }.take(8)
                itemsIndexed(
                    items = topLocal,
                    key = { _, t -> "add_${t.id}" },
                    contentType = { _, _ -> "track_row" },
                ) { idx, track ->
                    LyvoraTrackRow(
                        track = track,
                        trackNumber = idx + 1,
                        isActive = track.id == currentTrackId,
                        isPlaying = isPlaying && track.id == currentTrackId,
                        onClick = { onPlayTrack(track, topLocal) },
                        onToggleFavorite = { onToggleFavorite(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        modifier = Modifier.padding(horizontal = 14.dp),
                    )
                }
            }
        }

        // Collapsing Sticky Top Header
        CollapsingGlassHeader(
            title = "LYVORA",
            collapseProgress = headerCollapse,
            trailing = {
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
            },
            modifier = Modifier.align(Alignment.TopCenter),
        )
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
            .width(156.dp)
            .clip(LyvoraShapes.artworkCard)
            .clickable(onClick = onClick),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            TrackArtwork(
                track = track,
                shape = LyvoraShapes.artworkCard,
                targetSize = 200.dp,
                showBorder = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
            )
            if (isActive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.78f))
                        .border(0.6.dp, BorderStroke(0.6.dp, GlassHairline).brush, CircleShape)
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                ) {
                    AnimatedWaveformBars(isPlaying = isPlaying, color = accent)
                }
            }
        }
        Spacer(Modifier.height(9.dp))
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
            .clip(LyvoraShapes.artworkCard)
            .clickable(onClick = onClick),
    ) {
        TrackArtwork(
            track = album.tracks.firstOrNull(),
            shape = LyvoraShapes.artworkCard,
            targetSize = 220.dp,
            showBorder = true,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        )
        Spacer(Modifier.height(9.dp))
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
    trackNumber: Int? = null,
) {
    LyvoraTrackRow(
        track = track,
        isActive = isActive,
        isPlaying = isPlaying,
        onClick = onClick,
        trackNumber = trackNumber,
        onToggleFavorite = onToggleFavorite,
        onAddToPlaylist = onAddToPlaylist,
        modifier = modifier,
    )
}
