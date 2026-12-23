package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.Track
import com.example.data.remote.RemoteAlbumDetail
import com.example.data.remote.RemoteArtistDetail
import com.example.data.remote.RemoteCatalogItem
import com.example.data.remote.RemotePlaylistDetail
import com.example.data.remote.UiResource
import com.example.ui.components.AmbientGlowBackground
import com.example.ui.components.CollapsingGlassHeader
import com.example.ui.components.GlassEmptyState
import com.example.ui.components.GlassIconButton
import com.example.ui.components.LiquidGlassButton
import com.example.ui.components.LyvoraArtworkImage
import com.example.ui.components.LyvoraTrackRow
import com.example.ui.components.SectionHeader
import com.example.ui.components.SkeletonBox
import com.example.ui.components.SkeletonTrackRow
import com.example.ui.components.formatDuration
import com.example.ui.theme.AuraTheme
import com.example.ui.theme.LyvoraShapes
import com.example.ui.theme.LyvoraSpacing
import com.example.ui.theme.LyvoraTextStyles
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun RemoteArtworkImage(
    url: String?,
    contentDescription: String,
    shape: Shape = LyvoraShapes.artworkCard,
    targetSize: Dp = 240.dp,
    modifier: Modifier = Modifier,
) {
    LyvoraArtworkImage(
        url = url,
        contentDescription = contentDescription,
        shape = shape,
        targetSize = targetSize,
        showBorder = true,
        modifier = modifier,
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
    val listState = rememberLazyListState()
    val headerCollapse by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / 220f).coerceIn(0f, 1f)
        }
    }

    AmbientGlowBackground(
        accentPrimary = detail?.let { Color(it.accentPrimary) } ?: AuraTheme.glass.palette.glowPrimary,
        accentSecondary = detail?.let { Color(it.accentSecondary) } ?: AuraTheme.glass.palette.glowSecondary,
        intensity = 0.28f,
        modifier = Modifier.testTag("remote_album_detail"),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            when (resource) {
                UiResource.Idle, UiResource.Loading -> RemoteDetailSkeleton(Modifier.statusBarsPadding().padding(top = 68.dp))
                is UiResource.Error -> Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.Center) {
                    GlassEmptyState(
                        icon = Icons.Rounded.CloudOff,
                        title = "Couldn't load album",
                        subtitle = resource.message,
                        actionLabel = "Close",
                        onAction = onBack,
                    )
                }
                is UiResource.Success -> {
                    val album = resource.data
                    val totalMs = album.tracks.sumOf { it.durationMs }
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(top = 66.dp, bottom = bottomPadding.calculateBottomPadding() + 28.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxSize().statusBarsPadding(),
                    ) {
                        item(key = "yt_alb_hero") {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                RemoteArtworkImage(
                                    url = album.thumbnailUrl,
                                    contentDescription = album.title,
                                    shape = LyvoraShapes.artworkHero,
                                    targetSize = 540.dp,
                                    modifier = Modifier.size(224.dp),
                                )
                                Spacer(Modifier.height(18.dp))
                                Text(album.title, style = MaterialTheme.typography.displayMedium, color = TextPrimary, textAlign = TextAlign.Center)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    listOfNotNull(album.artist, album.year?.toString(), album.type).joinToString(" · "),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    "${album.tracks.size} tracks" + if (totalMs > 0L) " · ${formatDuration(totalMs)}" else "",
                                    style = LyvoraTextStyles.tabularDuration,
                                    color = TextMuted,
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
                                    LiquidGlassButton(
                                        text = "Play",
                                        primary = true,
                                        leadingIcon = Icons.Rounded.PlayArrow,
                                        onClick = { album.tracks.firstOrNull()?.let { onPlayTrack(it, album.tracks) } },
                                    )
                                    LiquidGlassButton(
                                        text = "Shuffle",
                                        leadingIcon = Icons.Rounded.Shuffle,
                                        onClick = {
                                            if (album.tracks.isNotEmpty()) {
                                                val shuffled = album.tracks.shuffled()
                                                onPlayTrack(shuffled.first(), shuffled)
                                            }
                                        },
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                            }
                        }
                        itemsIndexed(album.tracks, key = { _, t -> "yt_alb_${t.id}" }) { idx, track ->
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
                }
            }
            CollapsingGlassHeader(
                title = detail?.title ?: "",
                collapseProgress = if (detail != null) headerCollapse else 0f,
                leading = { GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack) },
                modifier = Modifier.align(Alignment.TopCenter),
            )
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
    val listState = rememberLazyListState()
    val headerCollapse by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / 220f).coerceIn(0f, 1f)
        }
    }

    AmbientGlowBackground(
        accentPrimary = detail?.let { Color(it.accentPrimary) } ?: AuraTheme.glass.palette.glowPrimary,
        accentSecondary = detail?.let { Color(it.accentSecondary) } ?: AuraTheme.glass.palette.glowSecondary,
        intensity = 0.28f,
        modifier = Modifier.testTag("remote_playlist_detail"),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            when (resource) {
                UiResource.Idle, UiResource.Loading -> RemoteDetailSkeleton(Modifier.statusBarsPadding().padding(top = 68.dp))
                is UiResource.Error -> Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.Center) {
                    GlassEmptyState(
                        icon = Icons.Rounded.CloudOff,
                        title = "Couldn't load playlist",
                        subtitle = resource.message,
                        actionLabel = "Close",
                        onAction = onBack,
                    )
                }
                is UiResource.Success -> {
                    val pl = resource.data
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(top = 66.dp, bottom = bottomPadding.calculateBottomPadding() + 28.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxSize().statusBarsPadding(),
                    ) {
                        item(key = "yt_pl_hero") {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                RemoteArtworkImage(
                                    url = pl.thumbnailUrl,
                                    contentDescription = pl.title,
                                    shape = LyvoraShapes.artworkHero,
                                    targetSize = 540.dp,
                                    modifier = Modifier.size(224.dp),
                                )
                                Spacer(Modifier.height(18.dp))
                                Text(pl.title, style = MaterialTheme.typography.displayMedium, color = TextPrimary, textAlign = TextAlign.Center)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    listOfNotNull(pl.author, pl.countText ?: "${pl.tracks.size} tracks").joinToString(" · "),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                )
                                if (!pl.description.isNullOrBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        pl.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMuted,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                                Spacer(Modifier.height(18.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    LiquidGlassButton(
                                        text = "Play",
                                        primary = true,
                                        leadingIcon = Icons.Rounded.PlayArrow,
                                        onClick = { pl.tracks.firstOrNull()?.let { onPlayTrack(it, pl.tracks) } },
                                    )
                                    LiquidGlassButton(
                                        text = "Shuffle",
                                        leadingIcon = Icons.Rounded.Shuffle,
                                        onClick = {
                                            if (pl.tracks.isNotEmpty()) {
                                                val shuffled = pl.tracks.shuffled()
                                                onPlayTrack(shuffled.first(), shuffled)
                                            }
                                        },
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                            }
                        }
                        itemsIndexed(pl.tracks, key = { _, t -> "yt_pl_${t.id}" }) { idx, track ->
                            LyvoraTrackRow(
                                track = track,
                                trackNumber = idx + 1,
                                isActive = track.id == currentTrackId,
                                isPlaying = isPlaying && track.id == currentTrackId,
                                onClick = { onPlayTrack(track, pl.tracks) },
                                onToggleFavorite = { onToggleFavorite(track) },
                                onAddToPlaylist = { onAddToPlaylist(track) },
                                modifier = Modifier.padding(horizontal = 14.dp),
                            )
                        }
                    }
                }
            }
            CollapsingGlassHeader(
                title = detail?.title ?: "",
                collapseProgress = if (detail != null) headerCollapse else 0f,
                leading = { GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack) },
                modifier = Modifier.align(Alignment.TopCenter),
            )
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
    val listState = rememberLazyListState()
    val headerCollapse by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / 200f).coerceIn(0f, 1f)
        }
    }

    AmbientGlowBackground(
        accentPrimary = detail?.let { Color(it.accentPrimary) } ?: AuraTheme.glass.palette.glowPrimary,
        accentSecondary = AuraTheme.glass.palette.glowSecondary,
        intensity = 0.28f,
        modifier = Modifier.testTag("remote_artist_detail"),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            when (resource) {
                UiResource.Idle, UiResource.Loading -> RemoteDetailSkeleton(Modifier.statusBarsPadding().padding(top = 68.dp), isCircle = true)
                is UiResource.Error -> Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.Center) {
                    GlassEmptyState(
                        icon = Icons.Rounded.CloudOff,
                        title = "Couldn't load artist",
                        subtitle = resource.message,
                        actionLabel = "Close",
                        onAction = onBack,
                    )
                }
                is UiResource.Success -> {
                    val artist = resource.data
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(top = 66.dp, bottom = bottomPadding.calculateBottomPadding() + 28.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize().statusBarsPadding(),
                    ) {
                        item(key = "yt_art_hero") {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                RemoteArtworkImage(
                                    url = artist.thumbnailUrl,
                                    contentDescription = artist.name,
                                    shape = CircleShape,
                                    targetSize = 420.dp,
                                    modifier = Modifier.size(172.dp),
                                )
                                Spacer(Modifier.height(16.dp))
                                Text(artist.name, style = MaterialTheme.typography.displayMedium, color = TextPrimary, textAlign = TextAlign.Center)
                                artist.subscriberCountText?.let {
                                    Text(it, style = LyvoraTextStyles.tabularDuration, color = TextSecondary)
                                }
                                if (!artist.description.isNullOrBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        artist.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMuted,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                                if (artist.topTracks.isNotEmpty()) {
                                    Spacer(Modifier.height(16.dp))
                                    LiquidGlassButton(
                                        text = "Play Top Songs",
                                        primary = true,
                                        leadingIcon = Icons.Rounded.PlayArrow,
                                        onClick = { onPlayTrack(artist.topTracks.first(), artist.topTracks) },
                                    )
                                }
                            }
                        }

                        if (artist.topTracks.isNotEmpty()) {
                            item(key = "art_top_hdr") { SectionHeader("Top Songs") }
                            itemsIndexed(artist.topTracks.take(10), key = { _, t -> "art_top_${t.id}" }) { idx, track ->
                                LyvoraTrackRow(
                                    track = track,
                                    trackNumber = idx + 1,
                                    isActive = track.id == currentTrackId,
                                    isPlaying = isPlaying && track.id == currentTrackId,
                                    onClick = { onPlayTrack(track, artist.topTracks) },
                                    onToggleFavorite = { onToggleFavorite(track) },
                                    onAddToPlaylist = { onAddToPlaylist(track) },
                                    modifier = Modifier.padding(horizontal = 14.dp),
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
                                        contentPadding = PaddingValues(horizontal = LyvoraSpacing.screenHorizontal),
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
            CollapsingGlassHeader(
                title = detail?.name ?: "",
                collapseProgress = if (detail != null) headerCollapse else 0f,
                leading = { GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack) },
                modifier = Modifier.align(Alignment.TopCenter),
            )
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
            .width(if (isArtist) 132.dp else 158.dp)
            .clip(LyvoraShapes.artworkCard)
            .clickable(onClick = onClick),
        horizontalAlignment = if (isArtist) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        RemoteArtworkImage(
            url = item.thumbnailUrl,
            contentDescription = item.title,
            shape = if (isArtist) CircleShape else LyvoraShapes.artworkCard,
            targetSize = if (isArtist) 200.dp else 240.dp,
            modifier = if (isArtist) {
                Modifier.size(128.dp)
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
            },
        )
        Spacer(Modifier.height(9.dp))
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
private fun RemoteDetailSkeleton(
    modifier: Modifier = Modifier,
    isCircle: Boolean = false,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(14.dp))
        SkeletonBox(
            shape = if (isCircle) CircleShape else LyvoraShapes.artworkHero,
            modifier = Modifier.size(if (isCircle) 172.dp else 220.dp),
        )
        Spacer(Modifier.height(18.dp))
        SkeletonBox(shape = CircleShape, modifier = Modifier.width(190.dp).height(22.dp))
        Spacer(Modifier.height(8.dp))
        SkeletonBox(shape = CircleShape, modifier = Modifier.width(120.dp).height(14.dp))
        Spacer(Modifier.height(26.dp))
        repeat(5) {
            SkeletonTrackRow()
        }
    }
}

@Composable
fun RemoteLoadingView(message: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        repeat(4) {
            SkeletonTrackRow()
        }
    }
}
