package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.Track
import com.example.data.remote.RemoteAlbumDetail
import com.example.data.remote.RemoteArtistDetail
import com.example.data.remote.RemoteCatalogItem
import com.example.data.remote.RemotePlaylistDetail
import com.example.data.remote.UiResource
import com.example.ui.components.AmbientGlowBackground
import com.example.ui.components.GlassEmptyState
import com.example.ui.components.GlassIconButton
import com.example.ui.components.formatDuration
import com.example.ui.theme.AuraTheme
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VoidBlack

@Composable
fun RemoteArtworkImage(
    url: String?,
    contentDescription: String,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(14.dp),
    modifier: Modifier = Modifier,
) {
    AsyncImage(
        model = ImageRequest.Builder(LocalContext.current)
            .data(url)
            .crossfade(true)
            .error(R.drawable.img_cover_midnight_1797876702280)
            .placeholder(R.drawable.img_cover_midnight_1797876702280)
            .build(),
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier.clip(shape),
    )
}

@Composable
fun RemoteAlbumDetailOverlay(
    resource: UiResource<RemoteAlbumDetail>,
    currentTrackId: String?,
    isPlaying: Boolean,
    bottomPadding: PaddingValues,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
) {
    BackHandler { onBack() }
    val detail = (resource as? UiResource.Success)?.data
    val glowA = detail?.let { Color(it.accentPrimary) } ?: AuraTheme.glass.palette.glowPrimary
    val glowB = detail?.let { Color(it.accentSecondary) } ?: AuraTheme.glass.palette.glowSecondary

    AmbientGlowBackground(
        accentPrimary = glowA,
        accentSecondary = glowB,
        intensity = 0.36f,
        modifier = Modifier.testTag("remote_album_detail"),
    ) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            }
            when (resource) {
                UiResource.Idle, UiResource.Loading -> RemoteLoadingView("Loading album…")
                is UiResource.Error -> GlassEmptyState(
                    icon = Icons.Rounded.CloudOff,
                    title = "Couldn't load album",
                    subtitle = resource.message,
                    actionLabel = "Close",
                    onAction = onBack,
                )
                is UiResource.Success -> {
                    val album = resource.data
                    val totalMs = album.tracks.sumOf { it.durationMs }
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = bottomPadding.calculateBottomPadding() + 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                RemoteArtworkImage(
                                    url = album.thumbnailUrl,
                                    contentDescription = album.title,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier
                                        .size(216.dp)
                                        .border(0.6.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp)),
                                )
                                Spacer(Modifier.height(18.dp))
                                Text(
                                    album.title,
                                    style = MaterialTheme.typography.displayMedium,
                                    color = TextPrimary,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    listOfNotNull(album.artist, album.year?.toString(), album.type).joinToString(" · "),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                )
                                Text(
                                    "${album.tracks.size} songs" + if (totalMs > 0L) " · ${formatDuration(totalMs)}" else "",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextTertiary,
                                )
                                if (!album.description.isNullOrBlank()) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        album.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                                Spacer(Modifier.height(18.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Button(
                                        onClick = { album.tracks.firstOrNull()?.let { onPlayTrack(it, album.tracks) } },
                                        colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = VoidBlack),
                                        shape = CircleShape,
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Play")
                                    }
                                    Surface(
                                        onClick = {
                                            if (album.tracks.isNotEmpty()) {
                                                val shuffled = album.tracks.shuffled()
                                                onPlayTrack(shuffled.first(), shuffled)
                                            }
                                        },
                                        shape = CircleShape,
                                        color = Color.White.copy(alpha = 0.08f),
                                        border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.14f)),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(Icons.Rounded.Shuffle, null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Shuffle", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                            }
                        }
                        items(album.tracks, key = { "yt_alb_${it.id}" }) { track ->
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
            }
        }
    }
}

@Composable
fun RemotePlaylistDetailOverlay(
    resource: UiResource<RemotePlaylistDetail>,
    currentTrackId: String?,
    isPlaying: Boolean,
    bottomPadding: PaddingValues,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
) {
    BackHandler { onBack() }
    val detail = (resource as? UiResource.Success)?.data
    val glowA = detail?.let { Color(it.accentPrimary) } ?: AuraTheme.glass.palette.glowPrimary
    val glowB = detail?.let { Color(it.accentSecondary) } ?: AuraTheme.glass.palette.glowSecondary

    AmbientGlowBackground(
        accentPrimary = glowA,
        accentSecondary = glowB,
        intensity = 0.36f,
        modifier = Modifier.testTag("remote_playlist_detail"),
    ) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            }
            when (resource) {
                UiResource.Idle, UiResource.Loading -> RemoteLoadingView("Loading playlist…")
                is UiResource.Error -> GlassEmptyState(
                    icon = Icons.Rounded.CloudOff,
                    title = "Couldn't load playlist",
                    subtitle = resource.message,
                    actionLabel = "Close",
                    onAction = onBack,
                )
                is UiResource.Success -> {
                    val pl = resource.data
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = bottomPadding.calculateBottomPadding() + 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                RemoteArtworkImage(
                                    url = pl.thumbnailUrl,
                                    contentDescription = pl.title,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier
                                        .size(216.dp)
                                        .border(0.6.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp)),
                                )
                                Spacer(Modifier.height(18.dp))
                                Text(pl.title, style = MaterialTheme.typography.displayMedium, color = TextPrimary, textAlign = TextAlign.Center)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    listOfNotNull(pl.author, pl.countText ?: "${pl.tracks.size} songs").joinToString(" · "),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                )
                                if (!pl.description.isNullOrBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        pl.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextTertiary,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                                Spacer(Modifier.height(18.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Button(
                                        onClick = { pl.tracks.firstOrNull()?.let { onPlayTrack(it, pl.tracks) } },
                                        colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = VoidBlack),
                                        shape = CircleShape,
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Play")
                                    }
                                    Surface(
                                        onClick = {
                                            if (pl.tracks.isNotEmpty()) {
                                                val shuffled = pl.tracks.shuffled()
                                                onPlayTrack(shuffled.first(), shuffled)
                                            }
                                        },
                                        shape = CircleShape,
                                        color = Color.White.copy(alpha = 0.08f),
                                        border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.14f)),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(Icons.Rounded.Shuffle, null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Shuffle", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                            }
                        }
                        items(pl.tracks, key = { "yt_pl_${it.id}" }) { track ->
                            TrackRowItem(
                                track = track,
                                isActive = track.id == currentTrackId,
                                isPlaying = isPlaying && track.id == currentTrackId,
                                onClick = { onPlayTrack(track, pl.tracks) },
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
}

@Composable
fun RemoteArtistDetailOverlay(
    resource: UiResource<RemoteArtistDetail>,
    currentTrackId: String?,
    isPlaying: Boolean,
    bottomPadding: PaddingValues,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
) {
    BackHandler { onBack() }
    val detail = (resource as? UiResource.Success)?.data
    val glowA = detail?.let { Color(it.accentPrimary) } ?: AuraTheme.glass.palette.glowPrimary

    AmbientGlowBackground(
        accentPrimary = glowA,
        accentSecondary = AuraTheme.glass.palette.glowSecondary,
        intensity = 0.36f,
        modifier = Modifier.testTag("remote_artist_detail"),
    ) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            }
            when (resource) {
                UiResource.Idle, UiResource.Loading -> RemoteLoadingView("Loading artist…")
                is UiResource.Error -> GlassEmptyState(
                    icon = Icons.Rounded.CloudOff,
                    title = "Couldn't load artist",
                    subtitle = resource.message,
                    actionLabel = "Close",
                    onAction = onBack,
                )
                is UiResource.Success -> {
                    val artist = resource.data
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = bottomPadding.calculateBottomPadding() + 24.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                RemoteArtworkImage(
                                    url = artist.thumbnailUrl,
                                    contentDescription = artist.name,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .size(164.dp)
                                        .border(0.8.dp, Color.White.copy(alpha = 0.16f), CircleShape),
                                )
                                Spacer(Modifier.height(16.dp))
                                Text(artist.name, style = MaterialTheme.typography.displayMedium, color = TextPrimary, textAlign = TextAlign.Center)
                                artist.subscriberCountText?.let {
                                    Text(it, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                                }
                                if (!artist.description.isNullOrBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        artist.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextTertiary,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                                if (artist.topTracks.isNotEmpty()) {
                                    Spacer(Modifier.height(16.dp))
                                    Button(
                                        onClick = { onPlayTrack(artist.topTracks.first(), artist.topTracks) },
                                        colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = VoidBlack),
                                        shape = CircleShape,
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Play Top Songs")
                                    }
                                }
                            }
                        }

                        if (artist.topTracks.isNotEmpty()) {
                            item { SectionHeader("Top Songs") }
                            items(artist.topTracks.take(10), key = { "art_top_${it.id}" }) { track ->
                                TrackRowItem(
                                    track = track,
                                    isActive = track.id == currentTrackId,
                                    isPlaying = isPlaying && track.id == currentTrackId,
                                    onClick = { onPlayTrack(track, artist.topTracks) },
                                    onToggleFavorite = { onToggleFavorite(track) },
                                    onAddToPlaylist = { onAddToPlaylist(track) },
                                    modifier = Modifier.padding(horizontal = 20.dp),
                                )
                            }
                        }

                        artist.sections
                            .filter { sec -> sec.items.any { it !is RemoteCatalogItem.Song } }
                            .forEach { section ->
                                item(key = "art_sec_${section.title}") {
                                    SectionHeader(section.title)
                                    Spacer(Modifier.height(10.dp))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 20.dp),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    ) {
                                        items(section.items, key = { "${section.title}_${it.id}" }) { item ->
                                            RemoteCatalogCard(
                                                item = item,
                                                onClick = {
                                                    when (item) {
                                                        is RemoteCatalogItem.Song -> onPlayTrack(item.track, section.items.filterIsInstance<RemoteCatalogItem.Song>().map { it.track })
                                                        is RemoteCatalogItem.AlbumSummary -> onOpenAlbum(item.id)
                                                        is RemoteCatalogItem.PlaylistSummary -> onOpenPlaylist(item.id)
                                                        is RemoteCatalogItem.ArtistSummary -> Unit
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                    }
                }
            }
        }
    }
}

@Composable
fun RemoteCatalogCard(
    item: RemoteCatalogItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isArtist = item is RemoteCatalogItem.ArtistSummary
    Column(
        modifier = modifier
            .width(if (isArtist) 128.dp else 156.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        horizontalAlignment = if (isArtist) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        RemoteArtworkImage(
            url = item.thumbnailUrl,
            contentDescription = item.title,
            shape = if (isArtist) CircleShape else RoundedCornerShape(14.dp),
            modifier = if (isArtist) {
                Modifier
                    .size(124.dp)
                    .border(0.6.dp, Color.White.copy(alpha = 0.14f), CircleShape)
            } else {
                Modifier
                    .fillMaxWidth()
                    .height(156.dp)
                    .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
            },
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (isArtist) TextAlign.Center else TextAlign.Start,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = item.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (isArtist) TextAlign.Center else TextAlign.Start,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun RemoteLoadingView(message: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(vertical = 48.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(
            color = TextSecondary,
            strokeWidth = 2.4.dp,
            modifier = Modifier.size(30.dp),
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
        )
    }
}
