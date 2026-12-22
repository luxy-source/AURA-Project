package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Album
import com.example.data.model.Artist
import com.example.data.model.LibraryTab
import com.example.data.model.Playlist
import com.example.data.model.Track
import com.example.ui.components.GlassEmptyState
import com.example.ui.components.GlassIconButton
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassPill
import com.example.ui.components.TrackArtwork
import com.example.ui.components.formatDuration
import com.example.ui.theme.AuraTheme
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

@Composable
fun LibraryScreen(
    selectedTab: LibraryTab,
    allTracks: List<Track>,
    favoriteTracks: List<Track>,
    recentTracks: List<Track>,
    localTracks: List<Track>,
    playlists: List<Playlist>,
    albums: List<Album>,
    artists: List<Artist>,
    selectedPlaylist: Playlist?,
    selectedAlbum: Album?,
    selectedArtist: Artist?,
    isScanning: Boolean,
    audioPermissionGranted: Boolean,
    currentTrackId: String?,
    isPlaying: Boolean,
    bottomContentPadding: PaddingValues,
    onSelectTab: (LibraryTab) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onOpenPlaylist: (String?) -> Unit,
    onOpenAlbum: (String?) -> Unit,
    onOpenArtist: (String?) -> Unit,
    onCreatePlaylist: () -> Unit,
    onRenamePlaylist: (Playlist) -> Unit,
    onDeletePlaylist: (Playlist) -> Unit,
    onPlayPlaylist: (Playlist, Boolean) -> Unit,
    onRemoveFromPlaylist: (String, String) -> Unit,
    onMoveInPlaylist: (Playlist, Int, Int) -> Unit,
    onRequestScanMedia: () -> Unit,
    onImportAudio: () -> Unit,
) {
    // Sub-screen details with BackHandler
    if (selectedPlaylist != null) {
        PlaylistDetailScreen(
            playlist = selectedPlaylist,
            allTracks = allTracks,
            currentTrackId = currentTrackId,
            isPlaying = isPlaying,
            bottomContentPadding = bottomContentPadding,
            onBack = { onOpenPlaylist(null) },
            onPlayTrack = { track, list -> onPlayTrack(track, list) },
            onPlayAll = { shuffle -> onPlayPlaylist(selectedPlaylist, shuffle) },
            onRename = { onRenamePlaylist(selectedPlaylist) },
            onDelete = { onDeletePlaylist(selectedPlaylist) },
            onRemoveTrack = { trackId -> onRemoveFromPlaylist(selectedPlaylist.id, trackId) },
            onMoveTrack = { from, to -> onMoveInPlaylist(selectedPlaylist, from, to) },
        )
        return
    }

    if (selectedAlbum != null) {
        AlbumDetailScreen(
            album = selectedAlbum,
            currentTrackId = currentTrackId,
            isPlaying = isPlaying,
            bottomContentPadding = bottomContentPadding,
            onBack = { onOpenAlbum(null) },
            onPlayTrack = { track, list -> onPlayTrack(track, list) },
            onToggleFavorite = onToggleFavorite,
            onAddToPlaylist = onAddToPlaylist,
        )
        return
    }

    if (selectedArtist != null) {
        ArtistDetailScreen(
            artist = selectedArtist,
            currentTrackId = currentTrackId,
            isPlaying = isPlaying,
            bottomContentPadding = bottomContentPadding,
            onBack = { onOpenArtist(null) },
            onPlayTrack = { track, list -> onPlayTrack(track, list) },
            onToggleFavorite = onToggleFavorite,
            onAddToPlaylist = onAddToPlaylist,
        )
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(
            top = 12.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("library_screen"),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Library", style = MaterialTheme.typography.displayMedium, color = TextPrimary)
                Row {
                    GlassIconButton(
                        icon = Icons.Rounded.FolderOpen,
                        contentDescription = "Import audio files",
                        onClick = onImportAudio,
                        modifier = Modifier.testTag("library_import_button"),
                    )
                    GlassIconButton(
                        icon = Icons.Rounded.Add,
                        contentDescription = "Create playlist",
                        onClick = onCreatePlaylist,
                        modifier = Modifier.testTag("library_create_playlist_button"),
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LibraryTab.entries.forEach { tab ->
                    LiquidGlassPill(
                        text = tab.label,
                        selected = selectedTab == tab,
                        onClick = { onSelectTab(tab) },
                        modifier = Modifier.testTag("lib_tab_${tab.name.lowercase()}"),
                    )
                }
            }
        }

        when (selectedTab) {
            LibraryTab.FAVORITES -> {
                if (favoriteTracks.isEmpty()) {
                    item {
                        GlassEmptyState(
                            icon = Icons.Rounded.Favorite,
                            title = "No favorites yet",
                            subtitle = "Tap the heart icon on any track to save it here for instant replay.",
                        )
                    }
                } else {
                    items(favoriteTracks, key = { "fav_${it.id}" }) { track ->
                        TrackRowItem(
                            track = track,
                            isActive = track.id == currentTrackId,
                            isPlaying = isPlaying && track.id == currentTrackId,
                            onClick = { onPlayTrack(track, favoriteTracks) },
                            onToggleFavorite = { onToggleFavorite(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                }
            }

            LibraryTab.PLAYLISTS -> {
                item {
                    LiquidGlassCard(
                        onClick = onCreatePlaylist,
                        elevated = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(AuraTheme.glass.palette.primary.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = AuraTheme.glass.palette.primary)
                            }
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Text("Create New Playlist", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text("Organize tracks, reorder, and shuffle", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                        }
                    }
                }
                items(playlists, key = { it.id }) { playlist ->
                    val tracksById = allTracks.associateBy { it.id }
                    val coverTrack = playlist.trackIds.firstOrNull()?.let { tracksById[it] }
                    LiquidGlassCard(
                        onClick = { onOpenPlaylist(playlist.id) },
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (coverTrack != null) {
                                TrackArtwork(
                                    track = coverTrack,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.size(56.dp),
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.White.copy(alpha = 0.1f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.QueueMusic, contentDescription = null, tint = TextSecondary)
                                }
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(playlist.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${playlist.trackIds.size} tracks · ${playlist.description}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { onPlayPlaylist(playlist, false) }) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play playlist", tint = AuraTheme.glass.palette.tertiary)
                            }
                        }
                    }
                }
            }

            LibraryTab.ALBUMS -> {
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        albums.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                pair.forEach { album ->
                                    AlbumCard(
                                        album = album,
                                        onClick = { onOpenAlbum(album.id) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            LibraryTab.ARTISTS -> {
                items(artists, key = { it.id }) { artist ->
                    LiquidGlassCard(
                        onClick = { onOpenArtist(artist.id) },
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TrackArtwork(
                                track = artist.tracks.firstOrNull(),
                                shape = CircleShape,
                                modifier = Modifier
                                    .size(52.dp)
                                    .border(1.dp, Color(artist.accentPrimary).copy(alpha = 0.6f), CircleShape),
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(artist.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text(
                                    "${artist.albumCount} album${if (artist.albumCount > 1) "s" else ""} · ${artist.tracks.size} tracks",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                            }
                        }
                    }
                }
            }

            LibraryTab.RECENT -> {
                if (recentTracks.isEmpty()) {
                    item {
                        GlassEmptyState(
                            icon = Icons.Rounded.History,
                            title = "No listening history yet",
                            subtitle = "Play any track to build your personal recently played list.",
                        )
                    }
                } else {
                    items(recentTracks, key = { "lib_rec_${it.id}" }) { track ->
                        TrackRowItem(
                            track = track,
                            isActive = track.id == currentTrackId,
                            isPlaying = isPlaying && track.id == currentTrackId,
                            onClick = { onPlayTrack(track, recentTracks) },
                            onToggleFavorite = { onToggleFavorite(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                }
            }

            LibraryTab.LOCAL -> {
                item {
                    LiquidGlassCard(
                        shape = RoundedCornerShape(18.dp),
                        elevated = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Device Audio Sources", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Scan songs via MediaStore or import MP3, FLAC, WAV, and M4A files directly via Storage Access Framework.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = onRequestScanMedia,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = TextPrimary,
                                        contentColor = Color.Black,
                                    ),
                                    shape = CircleShape,
                                    modifier = Modifier.weight(1f).testTag("scan_mediastore_button"),
                                ) {
                                    if (isScanning) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.Black)
                                    } else {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(17.dp))
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (audioPermissionGranted) "Rescan" else "Scan Device")
                                }
                                Surface(
                                    onClick = onImportAudio,
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.08f),
                                    border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.14f)),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(vertical = 10.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(17.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Import SAF", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                                    }
                                }
                            }
                        }
                    }
                }

                if (localTracks.isEmpty()) {
                    item {
                        GlassEmptyState(
                            icon = Icons.Rounded.LibraryMusic,
                            title = "No local audio added yet",
                            subtitle = "Grant audio permission to scan your device, or pick files securely with the system file picker.",
                        )
                    }
                } else {
                    items(localTracks, key = { "loc_${it.id}" }) { track ->
                        TrackRowItem(
                            track = track,
                            isActive = track.id == currentTrackId,
                            isPlaying = isPlaying && track.id == currentTrackId,
                            onClick = { onPlayTrack(track, localTracks) },
                            onToggleFavorite = { onToggleFavorite(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistDetailScreen(
    playlist: Playlist,
    allTracks: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    bottomContentPadding: PaddingValues,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onPlayAll: (Boolean) -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onRemoveTrack: (String) -> Unit,
    onMoveTrack: (Int, Int) -> Unit,
) {
    BackHandler { onBack() }
    val tracksById = allTracks.associateBy { it.id }
    val orderedTracks = playlist.trackIds.mapNotNull { tracksById[it] }
    val totalMs = orderedTracks.sumOf { it.durationMs }

    LazyColumn(
        contentPadding = PaddingValues(
            top = 12.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
                Row {
                    GlassIconButton(Icons.Rounded.Edit, "Rename playlist", onRename)
                    if (!playlist.isSystem) {
                        GlassIconButton(Icons.Rounded.Delete, "Delete playlist", onDelete)
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (orderedTracks.isNotEmpty()) {
                    TrackArtwork(
                        track = orderedTracks.first(),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .size(196.dp)
                            .border(0.6.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp)),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(196.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF1A1A20))
                            .border(0.6.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.QueueMusic, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(56.dp))
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(playlist.name, style = MaterialTheme.typography.displayMedium, color = TextPrimary)
                Spacer(Modifier.height(4.dp))
                Text(
                    "${orderedTracks.size} tracks · ${formatDuration(totalMs)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(4.dp))
                Text(playlist.description, style = MaterialTheme.typography.bodySmall, color = TextTertiary)
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = { onPlayAll(false) },
                        colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = Color.Black),
                        shape = CircleShape,
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Play")
                    }
                    Surface(
                        onClick = { onPlayAll(true) },
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.08f),
                        border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.14f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Shuffle", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                        }
                    }
                }
            }
        }

        if (orderedTracks.isEmpty()) {
            item {
                GlassEmptyState(
                    icon = Icons.Rounded.QueueMusic,
                    title = "This playlist is empty",
                    subtitle = "Tap the + button on any track in Home or Search to add it here.",
                )
            }
        } else {
            itemsIndexed(orderedTracks, key = { idx, t -> "${playlist.id}_${idx}_${t.id}" }) { index, track ->
                LiquidGlassCard(
                    onClick = { onPlayTrack(track, orderedTracks) },
                    shape = RoundedCornerShape(18.dp),
                    tintColor = if (track.id == currentTrackId) track.primaryColor.copy(alpha = 0.20f) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TrackArtwork(track = track, shape = RoundedCornerShape(12.dp), modifier = Modifier.size(46.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(track.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(track.artist, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1)
                        }
                        if (index > 0) {
                            IconButton(onClick = { onMoveTrack(index, index - 1) }) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", tint = TextSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                        if (index < orderedTracks.lastIndex) {
                            IconButton(onClick = { onMoveTrack(index, index + 1) }) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", tint = TextSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                        IconButton(onClick = { onRemoveTrack(track.id) }) {
                            Icon(Icons.Rounded.RemoveCircleOutline, contentDescription = "Remove track", tint = TextTertiary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumDetailScreen(
    album: Album,
    currentTrackId: String?,
    isPlaying: Boolean,
    bottomContentPadding: PaddingValues,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
) {
    BackHandler { onBack() }
    LazyColumn(
        contentPadding = PaddingValues(top = 12.dp, bottom = bottomContentPadding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
    ) {
        item {
            Box(modifier = Modifier.padding(horizontal = 12.dp)) {
                GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            }
        }
        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TrackArtwork(
                    track = album.tracks.firstOrNull(),
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.size(184.dp).border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(28.dp)),
                )
                Spacer(Modifier.height(16.dp))
                Text(album.title, style = MaterialTheme.typography.displayMedium, color = TextPrimary)
                Text("${album.artist} · ${album.year}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                Text("${album.tracks.size} tracks · ${formatDuration(album.totalDurationMs)}", style = MaterialTheme.typography.labelMedium, color = TextTertiary)
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = { album.tracks.firstOrNull()?.let { onPlayTrack(it, album.tracks) } },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF08090D)),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Play Album")
                }
            }
        }
        items(album.tracks, key = { "alb_t_${it.id}" }) { track ->
            TrackRowItem(
                track = track,
                isActive = track.id == currentTrackId,
                isPlaying = isPlaying && track.id == currentTrackId,
                onClick = { onPlayTrack(track, album.tracks) },
                onToggleFavorite = { onToggleFavorite(track) },
                onAddToPlaylist = { onAddToPlaylist(track) },
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
    }
}

@Composable
private fun ArtistDetailScreen(
    artist: Artist,
    currentTrackId: String?,
    isPlaying: Boolean,
    bottomContentPadding: PaddingValues,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
) {
    BackHandler { onBack() }
    LazyColumn(
        contentPadding = PaddingValues(top = 12.dp, bottom = bottomContentPadding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
    ) {
        item {
            Box(modifier = Modifier.padding(horizontal = 12.dp)) {
                GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            }
        }
        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TrackArtwork(
                    track = artist.tracks.firstOrNull(),
                    shape = CircleShape,
                    modifier = Modifier.size(144.dp).border(2.dp, Color(artist.accentPrimary).copy(alpha = 0.65f), CircleShape),
                )
                Spacer(Modifier.height(14.dp))
                Text(artist.name, style = MaterialTheme.typography.displayMedium, color = TextPrimary)
                Text("${artist.albumCount} albums · ${artist.tracks.size} tracks", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = { artist.tracks.firstOrNull()?.let { onPlayTrack(it, artist.tracks) } },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF08090D)),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Play Top Tracks")
                }
            }
        }
        items(artist.tracks, key = { "art_t_${it.id}" }) { track ->
            TrackRowItem(
                track = track,
                isActive = track.id == currentTrackId,
                isPlaying = isPlaying && track.id == currentTrackId,
                onClick = { onPlayTrack(track, artist.tracks) },
                onToggleFavorite = { onToggleFavorite(track) },
                onAddToPlaylist = { onAddToPlaylist(track) },
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
    }
}
