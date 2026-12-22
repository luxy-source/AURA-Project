package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Track
import com.example.data.remote.RemoteCatalogItem
import com.example.data.remote.RemoteSearchTab
import com.example.data.remote.UiResource
import com.example.ui.components.GlassEmptyState
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassPill
import com.example.ui.theme.AuraTheme
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    query: String,
    selectedSearchTab: RemoteSearchTab,
    remoteSearchState: UiResource<List<RemoteCatalogItem>>,
    localTracks: List<Track>,
    searchHistory: List<String>,
    currentTrackId: String?,
    isPlaying: Boolean,
    bottomContentPadding: PaddingValues,
    onQueryChange: (String) -> Unit,
    onSubmitQuery: (String) -> Unit,
    onSelectSearchTab: (RemoteSearchTab) -> Unit,
    onRetrySearch: () -> Unit,
    onDeleteHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    onPlayRemoteTrack: (Track, List<Track>) -> Unit,
    onPlayLocalTrack: (Track, List<Track>) -> Unit,
    onOpenRemoteAlbum: (String) -> Unit,
    onOpenRemoteArtist: (String) -> Unit,
    onOpenRemotePlaylist: (String) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val palette = AuraTheme.glass.palette
    val cleanQuery = query.trim()

    val suggestions = remember {
        listOf("Ambient", "Daft Punk", "Lo-fi Beats", "Coldplay", "Weeknd", "Hans Zimmer", "Synthwave")
    }

    val matchedLocalTracks = remember(cleanQuery, localTracks) {
        if (cleanQuery.isEmpty()) emptyList()
        else {
            val lower = cleanQuery.lowercase()
            localTracks.filter {
                it.title.lowercase().contains(lower) ||
                    it.artist.lowercase().contains(lower) ||
                    it.album.lowercase().contains(lower)
            }
        }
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
            .testTag("search_screen"),
    ) {
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text("Search", style = MaterialTheme.typography.displayMedium, color = TextPrimary)
                Spacer(Modifier.height(2.dp))
                Text(
                    "Live YouTube Music catalog via InnerTubeX",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.tertiary,
                )
                Spacer(Modifier.height(12.dp))

                // Glass Search Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color.White.copy(alpha = 0.11f), Color.White.copy(alpha = 0.06f)),
                            ),
                        )
                        .border(
                            0.9.dp,
                            Brush.linearGradient(
                                listOf(Color.White.copy(alpha = 0.28f), palette.secondary.copy(alpha = 0.22f)),
                            ),
                            RoundedCornerShape(22.dp),
                        )
                        .padding(start = 16.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.tertiary, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(12.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text("Search songs, artists, albums…", style = MaterialTheme.typography.bodyLarge, color = TextTertiary)
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextPrimary),
                            cursorBrush = SolidColor(palette.tertiary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                onSubmitQuery(query)
                                focusManager.clearFocus()
                            }),
                            modifier = Modifier.fillMaxWidth().testTag("search_input"),
                        )
                    }
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = TextSecondary)
                        }
                    }
                }
            }
        }

        // Filter Pills (Songs, Albums, Artists, Playlists)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RemoteSearchTab.entries.forEach { tab ->
                    LiquidGlassPill(
                        text = tab.label,
                        selected = selectedSearchTab == tab,
                        onClick = { onSelectSearchTab(tab) },
                        modifier = Modifier.testTag("search_filter_${tab.name.lowercase()}"),
                    )
                }
            }
        }

        if (cleanQuery.isEmpty()) {
            // Suggestions
            item {
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Rounded.TrendingUp, contentDescription = null, tint = palette.tertiary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Try Searching", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        suggestions.forEach { term ->
                            LiquidGlassPill(
                                text = term,
                                onClick = {
                                    onSubmitQuery(term)
                                    focusManager.clearFocus()
                                },
                            )
                        }
                    }
                }
            }

            if (searchHistory.isNotEmpty()) {
                item {
                    SectionHeader(title = "Recent Searches", actionLabel = "Clear", onAction = onClearHistory)
                }
                items(searchHistory, key = { "hist_$it" }) { item ->
                    LiquidGlassCard(
                        onClick = { onSubmitQuery(item) },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.History, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(item, style = MaterialTheme.typography.bodyLarge, color = TextPrimary, modifier = Modifier.weight(1f))
                            IconButton(onClick = { onDeleteHistory(item) }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove history item", tint = TextTertiary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Browse Vibe Chips
            item {
                SectionHeader(title = "Explore Moods")
                Spacer(Modifier.height(10.dp))
                val vibes = listOf(
                    "Focus Instrumental" to Pair(Color(0xFF5B21B6), Color(0xFF1D4ED8)),
                    "Late Night Chill" to Pair(Color(0xFF0E7490), Color(0xFF4F46E5)),
                    "Indie Electronic" to Pair(Color(0xFF9D174D), Color(0xFF6D28D9)),
                    "Deep Ambient" to Pair(Color(0xFF0F766E), Color(0xFF2563EB)),
                )
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    vibes.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { (label, colors) ->
                                Surface(
                                    onClick = { onSubmitQuery(label) },
                                    shape = RoundedCornerShape(20.dp),
                                    color = Color.Transparent,
                                    border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.18f)),
                                    modifier = Modifier.weight(1f).height(76.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Brush.linearGradient(listOf(colors.first.copy(alpha = 0.65f), colors.second.copy(alpha = 0.45f))))
                                            .padding(14.dp),
                                        contentAlignment = Alignment.BottomStart,
                                    ) {
                                        Text(label, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 2)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Remote YouTube Music Search Results
            when (remoteSearchState) {
                UiResource.Idle -> Unit
                UiResource.Loading -> item {
                    RemoteLoadingView("Searching YouTube Music…")
                }
                is UiResource.Error -> item {
                    GlassEmptyState(
                        icon = Icons.Rounded.CloudOff,
                        title = "Search failed",
                        subtitle = remoteSearchState.message,
                        actionLabel = "Retry",
                        onAction = onRetrySearch,
                    )
                }
                is UiResource.Success -> {
                    val items = remoteSearchState.data
                    if (items.isEmpty()) {
                        item {
                            GlassEmptyState(
                                icon = Icons.Rounded.SearchOff,
                                title = "No ${selectedSearchTab.label.lowercase()} found",
                                subtitle = "Try a different query or switch search category tabs.",
                            )
                        }
                    } else {
                        val songsList = items.filterIsInstance<RemoteCatalogItem.Song>().map { it.track }
                        item {
                            SectionHeader(title = "YouTube Music · ${selectedSearchTab.label} (${items.size})")
                        }
                        items(items, key = { "yt_sr_${selectedSearchTab.name}_${it.id}" }) { item ->
                            when (item) {
                                is RemoteCatalogItem.Song -> TrackRowItem(
                                    track = item.track,
                                    isActive = item.track.id == currentTrackId,
                                    isPlaying = isPlaying && item.track.id == currentTrackId,
                                    onClick = {
                                        onSubmitQuery(query)
                                        onPlayRemoteTrack(item.track, songsList)
                                    },
                                    onToggleFavorite = { onToggleFavorite(item.track) },
                                    onAddToPlaylist = { onAddToPlaylist(item.track) },
                                    modifier = Modifier.padding(horizontal = 20.dp),
                                )
                                is RemoteCatalogItem.AlbumSummary -> RemoteEntityRow(
                                    title = item.title,
                                    subtitle = listOfNotNull(item.subtitle, item.year?.toString()).joinToString(" · "),
                                    thumbnailUrl = item.thumbnailUrl,
                                    isCircle = false,
                                    onClick = { onOpenRemoteAlbum(item.id) },
                                )
                                is RemoteCatalogItem.ArtistSummary -> RemoteEntityRow(
                                    title = item.title,
                                    subtitle = item.subtitle,
                                    thumbnailUrl = item.thumbnailUrl,
                                    isCircle = true,
                                    onClick = { onOpenRemoteArtist(item.id) },
                                )
                                is RemoteCatalogItem.PlaylistSummary -> RemoteEntityRow(
                                    title = item.title,
                                    subtitle = item.subtitle,
                                    thumbnailUrl = item.thumbnailUrl,
                                    isCircle = false,
                                    onClick = { onOpenRemotePlaylist(item.id) },
                                )
                            }
                        }
                    }
                }
            }

            // Local device matches clearly separated below
            if (matchedLocalTracks.isNotEmpty()) {
                item { SectionHeader(title = "In Your Local Library (${matchedLocalTracks.size})") }
                items(matchedLocalTracks, key = { "loc_sr_${it.id}" }) { track ->
                    TrackRowItem(
                        track = track,
                        isActive = track.id == currentTrackId,
                        isPlaying = isPlaying && track.id == currentTrackId,
                        onClick = { onPlayLocalTrack(track, matchedLocalTracks) },
                        onToggleFavorite = { onToggleFavorite(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RemoteEntityRow(
    title: String,
    subtitle: String,
    thumbnailUrl: String?,
    isCircle: Boolean,
    onClick: () -> Unit,
) {
    LiquidGlassCard(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RemoteArtworkImage(
                url = thumbnailUrl,
                contentDescription = title,
                shape = if (isCircle) CircleShape else RoundedCornerShape(12.dp),
                modifier = Modifier.size(52.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = "Open", tint = TextTertiary)
        }
    }
}
