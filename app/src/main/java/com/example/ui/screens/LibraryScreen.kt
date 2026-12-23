package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Album
import com.example.data.model.Artist
import com.example.data.model.LibraryTab
import com.example.data.model.Playlist
import com.example.data.model.Track
import com.example.ui.components.CollapsingGlassHeader
import com.example.ui.components.GlassEmptyState
import com.example.ui.components.GlassIconButton
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassDialog
import com.example.ui.components.LiquidGlassPill
import com.example.ui.components.LyvoraTrackRow
import com.example.ui.components.TrackArtwork
import com.example.ui.components.formatDuration
import com.example.ui.theme.AuraTheme
import com.example.ui.theme.GlassHairline
import com.example.ui.theme.LyvoraShapes
import com.example.ui.theme.LyvoraSpacing
import com.example.ui.theme.LyvoraTextStyles
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VelvetRose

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
            onToggleFavorite = onToggleFavorite,
            onAddToPlaylist = onAddToPlaylist,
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

    val listState = rememberLazyListState()
    val headerCollapse by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / 160f).coerceIn(0f, 1f)
        }
    }
    var playlistGridMode by remember { mutableStateOf(true) }
    val tracksById = remember(allTracks) { allTracks.associateBy { it.id } }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                top = 66.dp,
                bottom = bottomContentPadding.calculateBottomPadding() + 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .testTag("library_screen"),
        ) {
            item(key = "lib_title", contentType = "header") {
                Text(
                    "Library",
                    style = MaterialTheme.typography.displayLarge,
                    color = TextPrimary,
                    modifier = Modifier.padding(horizontal = LyvoraSpacing.screenHorizontal),
                )
            }

            item(key = "lib_tabs", contentType = "pills") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = LyvoraSpacing.screenHorizontal),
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
                        item(key = "fav_empty", contentType = "empty") {
                            GlassEmptyState(
                                icon = Icons.Rounded.Favorite,
                                title = "No favorites yet",
                                subtitle = "Tap the heart icon on any track to save it here for instant replay.",
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = favoriteTracks,
                            key = { _, t -> "fav_${t.id}" },
                            contentType = { _, _ -> "track_row" },
                        ) { idx, track ->
                            LyvoraTrackRow(
                                track = track,
                                trackNumber = idx + 1,
                                isActive = track.id == currentTrackId,
                                isPlaying = isPlaying && track.id == currentTrackId,
                                onClick = { onPlayTrack(track, favoriteTracks) },
                                onToggleFavorite = { onToggleFavorite(track) },
                                onAddToPlaylist = { onAddToPlaylist(track) },
                                modifier = Modifier.padding(horizontal = 14.dp),
                            )
                        }
                    }
                }

                LibraryTab.PLAYLISTS -> {
                    item(key = "pl_controls", contentType = "controls") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = LyvoraSpacing.screenHorizontal),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            LiquidGlassButton(
                                text = "New Playlist",
                                primary = true,
                                leadingIcon = Icons.Rounded.Add,
                                onClick = onCreatePlaylist,
                            )
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.06f))
                                    .border(0.6.dp, GlassHairline, CircleShape),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = { playlistGridMode = true },
                                    modifier = Modifier.testTag("playlist_view_grid"),
                                ) {
                                    Icon(
                                        Icons.Rounded.GridView,
                                        contentDescription = "Grid view",
                                        tint = if (playlistGridMode) TextPrimary else TextMuted,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { playlistGridMode = false },
                                    modifier = Modifier.testTag("playlist_view_list"),
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.ViewList,
                                        contentDescription = "List view",
                                        tint = if (!playlistGridMode) TextPrimary else TextMuted,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }

                    if (playlists.isEmpty()) {
                        item(key = "pl_empty", contentType = "empty") {
                            GlassEmptyState(
                                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                title = "No playlists yet",
                                subtitle = "Create a playlist to collect tracks, reorder songs, and shuffle anytime.",
                                actionLabel = "New Playlist",
                                onAction = onCreatePlaylist,
                            )
                        }
                    } else if (playlistGridMode) {
                        item(key = "pl_grid", contentType = "grid") {
                            Column(
                                modifier = Modifier.padding(horizontal = LyvoraSpacing.screenHorizontal),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                playlists.chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    ) {
                                        pair.forEach { playlist ->
                                            val coverTrack = playlist.trackIds.firstOrNull()?.let { tracksById[it] }
                                            PlaylistGridCard(
                                                playlist = playlist,
                                                coverTrack = coverTrack,
                                                onClick = { onOpenPlaylist(playlist.id) },
                                                onPlay = { onPlayPlaylist(playlist, false) },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    } else {
                        items(
                            items = playlists,
                            key = { it.id },
                            contentType = { "playlist_row" },
                        ) { playlist ->
                            val coverTrack = playlist.trackIds.firstOrNull()?.let { tracksById[it] }
                            LiquidGlassCard(
                                onClick = { onOpenPlaylist(playlist.id) },
                                shape = LyvoraShapes.card,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = LyvoraSpacing.screenHorizontal),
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
                                            shape = LyvoraShapes.artworkMedium,
                                            targetSize = 112.dp,
                                            showBorder = true,
                                            modifier = Modifier.size(56.dp),
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(LyvoraShapes.artworkMedium)
                                                .background(Color.White.copy(alpha = 0.06f))
                                                .border(0.6.dp, GlassHairline, LyvoraShapes.artworkMedium),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = TextSecondary)
                                        }
                                    }
                                    Spacer(Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            playlist.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            "${playlist.trackIds.size} tracks · ${playlist.description}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    IconButton(onClick = { onPlayPlaylist(playlist, false) }) {
                                        Icon(Icons.Rounded.PlayArrow, "Play playlist", tint = TextPrimary)
                                    }
                                }
                            }
                        }
                    }
                }

                LibraryTab.ALBUMS -> {
                    if (albums.isEmpty()) {
                        item(key = "alb_empty", contentType = "empty") {
                            GlassEmptyState(
                                icon = Icons.Rounded.LibraryMusic,
                                title = "No albums yet",
                                subtitle = "Scan your device library or import audio files to browse albums here.",
                            )
                        }
                    } else {
                        item(key = "alb_grid", contentType = "grid") {
                            Column(
                                modifier = Modifier.padding(horizontal = LyvoraSpacing.screenHorizontal),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                albums.chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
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
                }

                LibraryTab.ARTISTS -> {
                    items(artists, key = { it.id }, contentType = { "artist_row" }) { artist ->
                        LiquidGlassCard(
                            onClick = { onOpenArtist(artist.id) },
                            shape = LyvoraShapes.card,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = LyvoraSpacing.screenHorizontal),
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
                                    targetSize = 112.dp,
                                    showBorder = true,
                                    modifier = Modifier.size(52.dp),
                                )
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(artist.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                        item(key = "rec_empty", contentType = "empty") {
                            GlassEmptyState(
                                icon = Icons.Rounded.History,
                                title = "No listening history yet",
                                subtitle = "Play any track to build your personal recently played list.",
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = recentTracks,
                            key = { _, t -> "lib_rec_${t.id}" },
                            contentType = { _, _ -> "track_row" },
                        ) { idx, track ->
                            LyvoraTrackRow(
                                track = track,
                                trackNumber = idx + 1,
                                isActive = track.id == currentTrackId,
                                isPlaying = isPlaying && track.id == currentTrackId,
                                onClick = { onPlayTrack(track, recentTracks) },
                                onToggleFavorite = { onToggleFavorite(track) },
                                onAddToPlaylist = { onAddToPlaylist(track) },
                                modifier = Modifier.padding(horizontal = 14.dp),
                            )
                        }
                    }
                }

                LibraryTab.LOCAL -> {
                    item(key = "local_sources", contentType = "card") {
                        LiquidGlassCard(
                            shape = LyvoraShapes.card,
                            elevated = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = LyvoraSpacing.screenHorizontal),
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text("Device Audio Sources", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Scan songs via MediaStore or import MP3, FLAC, WAV, and M4A files via Storage Access Framework.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                                Spacer(Modifier.height(14.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    LiquidGlassButton(
                                        text = if (isScanning) "Scanning…" else if (audioPermissionGranted) "Rescan" else "Scan Device",
                                        primary = true,
                                        leadingIcon = if (isScanning) null else Icons.Rounded.Refresh,
                                        onClick = onRequestScanMedia,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("scan_mediastore_button"),
                                    )
                                    LiquidGlassButton(
                                        text = "Import SAF",
                                        leadingIcon = Icons.Rounded.FolderOpen,
                                        onClick = onImportAudio,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (isScanning) {
                                    Spacer(Modifier.height(10.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(
                                            color = TextSecondary,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("Scanning MediaStore…", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    }
                                }
                            }
                        }
                    }

                    if (localTracks.isEmpty()) {
                        item(key = "local_empty", contentType = "empty") {
                            GlassEmptyState(
                                icon = Icons.Rounded.LibraryMusic,
                                title = "No local audio added yet",
                                subtitle = "Grant audio permission to scan your device, or pick files with the system file picker.",
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = localTracks,
                            key = { _, t -> "loc_${t.id}" },
                            contentType = { _, _ -> "track_row" },
                        ) { idx, track ->
                            LyvoraTrackRow(
                                track = track,
                                trackNumber = idx + 1,
                                isActive = track.id == currentTrackId,
                                isPlaying = isPlaying && track.id == currentTrackId,
                                onClick = { onPlayTrack(track, localTracks) },
                                onToggleFavorite = { onToggleFavorite(track) },
                                onAddToPlaylist = { onAddToPlaylist(track) },
                                modifier = Modifier.padding(horizontal = 14.dp),
                            )
                        }
                    }
                }
            }
        }

        CollapsingGlassHeader(
            title = "Library",
            collapseProgress = headerCollapse,
            trailing = {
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
            },
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

@Composable
private fun PlaylistGridCard(
    playlist: Playlist,
    coverTrack: Track?,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LiquidGlassCard(
        onClick = onClick,
        shape = LyvoraShapes.card,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
            ) {
                if (coverTrack != null) {
                    TrackArtwork(
                        track = coverTrack,
                        shape = LyvoraShapes.artworkCard,
                        targetSize = 240.dp,
                        showBorder = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(LyvoraShapes.artworkCard)
                            .background(Color.White.copy(alpha = 0.05f))
                            .border(0.6.dp, GlassHairline, LyvoraShapes.artworkCard),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = TextSecondary, modifier = Modifier.size(34.dp))
                    }
                }
                IconButton(
                    onClick = onPlay,
                    modifier = Modifier.align(Alignment.BottomEnd),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(TextPrimary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.PlayArrow, "Play ${playlist.name}", tint = ObsidianBlack, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                playlist.name,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${playlist.trackIds.size} tracks",
                style = LyvoraTextStyles.tabularDuration,
                color = TextSecondary,
                maxLines = 1,
            )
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
    onToggleFavorite: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onRemoveTrack: (String) -> Unit,
    onMoveTrack: (Int, Int) -> Unit,
) {
    BackHandler { onBack() }
    val tracksById = remember(allTracks) { allTracks.associateBy { it.id } }
    val orderedTracks = remember(playlist.trackIds, tracksById) {
        playlist.trackIds.mapNotNull { tracksById[it] }
    }
    val totalMs = remember(orderedTracks) { orderedTracks.sumOf { it.durationMs } }
    val listState = rememberLazyListState()
    val headerCollapse by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / 240f).coerceIn(0f, 1f)
        }
    }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                top = 66.dp,
                bottom = bottomContentPadding.calculateBottomPadding() + 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            item(key = "pl_detail_hero", contentType = "hero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (orderedTracks.isNotEmpty()) {
                        TrackArtwork(
                            track = orderedTracks.first(),
                            shape = LyvoraShapes.artworkHero,
                            targetSize = 480.dp,
                            showBorder = true,
                            modifier = Modifier.size(220.dp),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(220.dp)
                                .clip(LyvoraShapes.artworkHero)
                                .background(Color(0xFF141417))
                                .border(0.6.dp, GlassHairline, LyvoraShapes.artworkHero),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = TextSecondary, modifier = Modifier.size(56.dp))
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Text(
                        playlist.name,
                        style = MaterialTheme.typography.displayMedium,
                        color = TextPrimary,
                        textAlign = TextAlign.Center,
                    )
                    if (playlist.description.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            playlist.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${orderedTracks.size} tracks · ${formatDuration(totalMs)}",
                        style = LyvoraTextStyles.tabularDuration,
                        color = TextMuted,
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        LiquidGlassButton(
                            text = "Play",
                            primary = true,
                            leadingIcon = Icons.Rounded.PlayArrow,
                            onClick = { onPlayAll(false) },
                        )
                        LiquidGlassButton(
                            text = "Shuffle",
                            leadingIcon = Icons.Rounded.Shuffle,
                            onClick = { onPlayAll(true) },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }

            if (orderedTracks.isEmpty()) {
                item(key = "pl_det_empty", contentType = "empty") {
                    GlassEmptyState(
                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                        title = "This playlist is empty",
                        subtitle = "Tap the menu on any track in Home or Search to add it here.",
                    )
                }
            } else {
                itemsIndexed(
                    items = orderedTracks,
                    key = { idx, t -> "${playlist.id}_${idx}_${t.id}" },
                    contentType = { _, _ -> "track_row" },
                ) { index, track ->
                    LyvoraTrackRow(
                        track = track,
                        trackNumber = index + 1,
                        isActive = track.id == currentTrackId,
                        isPlaying = isPlaying && track.id == currentTrackId,
                        onClick = { onPlayTrack(track, orderedTracks) },
                        onToggleFavorite = { onToggleFavorite(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        onMoveUp = if (index > 0) ({ onMoveTrack(index, index - 1) }) else null,
                        onMoveDown = if (index < orderedTracks.lastIndex) ({ onMoveTrack(index, index + 1) }) else null,
                        onRemoveFromPlaylist = { onRemoveTrack(track.id) },
                        modifier = Modifier.padding(horizontal = 14.dp),
                    )
                }
            }
        }

        CollapsingGlassHeader(
            title = playlist.name,
            collapseProgress = headerCollapse,
            leading = {
                GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            },
            trailing = {
                Row {
                    GlassIconButton(Icons.Rounded.Edit, "Rename playlist", onRename)
                    if (!playlist.isSystem) {
                        GlassIconButton(Icons.Rounded.Delete, "Delete playlist", { showDeleteConfirm = true })
                    }
                }
            },
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }

    if (showDeleteConfirm) {
        LiquidGlassDialog(onDismissRequest = { showDeleteConfirm = false }) {
            Text("Delete Playlist?", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
            Spacer(Modifier.height(8.dp))
            Text(
                "\"${playlist.name}\" will be permanently removed. Your tracks stay safe in your library.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LiquidGlassButton(
                    text = "Cancel",
                    onClick = { showDeleteConfirm = false },
                    modifier = Modifier.weight(1f),
                )
                LiquidGlassButton(
                    text = "Delete",
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    modifier = Modifier.weight(1f),
                )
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
    val listState = rememberLazyListState()
    val headerCollapse by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / 220f).coerceIn(0f, 1f)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 66.dp, bottom = bottomContentPadding.calculateBottomPadding() + 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
        ) {
            item(key = "alb_hero") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    TrackArtwork(
                        track = album.tracks.firstOrNull(),
                        shape = LyvoraShapes.artworkHero,
                        targetSize = 480.dp,
                        showBorder = true,
                        modifier = Modifier.size(210.dp),
                    )
                    Spacer(Modifier.height(18.dp))
                    Text(album.title, style = MaterialTheme.typography.displayMedium, color = TextPrimary, textAlign = TextAlign.Center)
                    Text("${album.artist} · ${album.year}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    Text(
                        "${album.tracks.size} tracks · ${formatDuration(album.totalDurationMs)}",
                        style = LyvoraTextStyles.tabularDuration,
                        color = TextMuted,
                    )
                    Spacer(Modifier.height(16.dp))
                    LiquidGlassButton(
                        text = "Play Album",
                        primary = true,
                        leadingIcon = Icons.Rounded.PlayArrow,
                        onClick = { album.tracks.firstOrNull()?.let { onPlayTrack(it, album.tracks) } },
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
            itemsIndexed(album.tracks, key = { _, t -> "alb_t_${t.id}" }) { idx, track ->
                LyvoraTrackRow(
                    track = track,
                    trackNumber = idx + 1,
                    isActive = track.id == currentTrackId,
                    isPlaying = isPlaying && track.id == currentTrackId,
                    onClick = { onPlayTrack(track, album.tracks) },
                    onToggleFavorite = { onToggleFavorite(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) },
                    modifier = Modifier.padding(horizontal = 14.dp),
                )
            }
        }
        CollapsingGlassHeader(
            title = album.title,
            collapseProgress = headerCollapse,
            leading = { GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack) },
            modifier = Modifier.align(Alignment.TopCenter),
        )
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
    val listState = rememberLazyListState()
    val headerCollapse by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / 200f).coerceIn(0f, 1f)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 66.dp, bottom = bottomContentPadding.calculateBottomPadding() + 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
        ) {
            item(key = "art_hero") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    TrackArtwork(
                        track = artist.tracks.firstOrNull(),
                        shape = CircleShape,
                        targetSize = 360.dp,
                        showBorder = true,
                        modifier = Modifier.size(164.dp),
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(artist.name, style = MaterialTheme.typography.displayMedium, color = TextPrimary, textAlign = TextAlign.Center)
                    Text("${artist.albumCount} albums · ${artist.tracks.size} tracks", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    Spacer(Modifier.height(16.dp))
                    LiquidGlassButton(
                        text = "Play Top Tracks",
                        primary = true,
                        leadingIcon = Icons.Rounded.PlayArrow,
                        onClick = { artist.tracks.firstOrNull()?.let { onPlayTrack(it, artist.tracks) } },
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
            itemsIndexed(artist.tracks, key = { _, t -> "art_t_${t.id}" }) { idx, track ->
                LyvoraTrackRow(
                    track = track,
                    trackNumber = idx + 1,
                    isActive = track.id == currentTrackId,
                    isPlaying = isPlaying && track.id == currentTrackId,
                    onClick = { onPlayTrack(track, artist.tracks) },
                    onToggleFavorite = { onToggleFavorite(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) },
                    modifier = Modifier.padding(horizontal = 14.dp),
                )
            }
        }
        CollapsingGlassHeader(
            title = artist.name,
            collapseProgress = headerCollapse,
            leading = { GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack) },
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}
