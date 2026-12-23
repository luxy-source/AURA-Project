package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import com.example.ui.components.LyvoraTrackRow
import com.example.ui.components.SectionHeader
import com.example.ui.components.SkeletonTrackRow
import com.example.ui.theme.AuraTheme
import com.example.ui.theme.GlassHairline
import com.example.ui.theme.LyvoraShapes
import com.example.ui.theme.LyvoraSpacing
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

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
    val accent = AuraTheme.glass.palette.primary
    val cleanQuery = query.trim()
    var isFocused by remember { mutableStateOf(false) }

    val borderColor by animateColorAsState(
        targetValue = if (isFocused) Color.White.copy(alpha = 0.34f) else GlassHairline,
        animationSpec = tween(200),
        label = "searchBorder",
    )
    val fieldBg by animateColorAsState(
        targetValue = if (isFocused) Color(0xE61A1A1E) else Color(0xCC121215),
        animationSpec = tween(200),
        label = "searchBg",
    )

    val suggestions = remember {
        listOf("Ambient", "Daft Punk", "Lo-fi", "Coldplay", "Weeknd", "Hans Zimmer", "Synthwave")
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
            top = 14.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding()
            .testTag("search_screen"),
    ) {
        item(key = "search_header", contentType = "header") {
            Column(modifier = Modifier.padding(horizontal = LyvoraSpacing.screenHorizontal)) {
                Text("Search", style = MaterialTheme.typography.displayLarge, color = TextPrimary)
                Spacer(Modifier.height(14.dp))

                // Floating Liquid Glass Search Bar with animated focus rim
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(LyvoraShapes.searchField)
                        .background(fieldBg)
                        .border(0.8.dp, borderColor, LyvoraShapes.searchField)
                        .padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = null,
                        tint = if (isFocused) TextPrimary else TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                "Artists, songs, albums, playlists",
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextPrimary),
                            cursorBrush = SolidColor(accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                onSubmitQuery(query)
                                focusManager.clearFocus()
                            }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isFocused = it.isFocused }
                                .testTag("search_input"),
                        )
                    }
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = TextSecondary,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }
        }

        // Category Filter Pills
        item(key = "search_tabs", contentType = "pills") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = LyvoraSpacing.screenHorizontal),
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
            item(key = "search_suggestions", contentType = "chips") {
                Column(modifier = Modifier.padding(horizontal = LyvoraSpacing.screenHorizontal)) {
                    Text("Suggested", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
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
                item(key = "search_hist_hdr", contentType = "header") {
                    SectionHeader(title = "Recent Searches", actionLabel = "Clear", onAction = onClearHistory)
                }
                items(
                    items = searchHistory,
                    key = { "hist_$it" },
                    contentType = { "history" },
                ) { item ->
                    LiquidGlassCard(
                        onClick = { onSubmitQuery(item) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = LyvoraSpacing.screenHorizontal),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.History, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(
                                item,
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { onDeleteHistory(item) }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove history item", tint = TextMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Minimal Smoked-Glass Mood Browse Cards
            item(key = "search_moods", contentType = "moods") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader(title = "Browse")
                    val vibes = listOf(
                        "Focus Instrumental" to Pair(Color(0xFF1D1D21), Color(0xFF0E0E10)),
                        "Late Night Chill" to Pair(Color(0xFF21181B), Color(0xFF0F0D0E)),
                        "Indie Electronic" to Pair(Color(0xFF181D24), Color(0xFF0D0F12)),
                        "Deep Ambient" to Pair(Color(0xFF18201E), Color(0xFF0C0F0E)),
                    )
                    Column(
                        modifier = Modifier.padding(horizontal = LyvoraSpacing.screenHorizontal),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        vibes.chunked(2).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEach { (label, colors) ->
                                    Surface(
                                        onClick = {
                                            onSubmitQuery(label)
                                            focusManager.clearFocus()
                                        },
                                        shape = LyvoraShapes.card,
                                        color = Color.Transparent,
                                        border = BorderStroke(0.6.dp, GlassHairline),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(84.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Brush.linearGradient(listOf(colors.first, colors.second)))
                                                .padding(14.dp),
                                            contentAlignment = Alignment.BottomStart,
                                        ) {
                                            Text(
                                                label,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = TextPrimary,
                                                maxLines = 2,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            when (remoteSearchState) {
                UiResource.Idle -> Unit
                UiResource.Loading -> {
                    items(6, key = { "sr_skel_$it" }, contentType = { "skeleton" }) {
                        SkeletonTrackRow(modifier = Modifier.padding(horizontal = LyvoraSpacing.screenHorizontal))
                    }
                }
                is UiResource.Error -> item(key = "sr_err", contentType = "error") {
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
                        item(key = "sr_empty", contentType = "empty") {
                            GlassEmptyState(
                                icon = Icons.Rounded.SearchOff,
                                title = "No ${selectedSearchTab.label.lowercase()} found",
                                subtitle = "Try a different search term or switch categories.",
                            )
                        }
                    } else {
                        val songsList = items.filterIsInstance<RemoteCatalogItem.Song>().map { it.track }
                        item(key = "sr_count", contentType = "header") {
                            SectionHeader(title = "${selectedSearchTab.label} (${items.size})")
                        }
                        itemsIndexed(
                            items = items,
                            key = { idx, it -> "yt_sr_${selectedSearchTab.name}_${idx}_${it.id}" },
                            contentType = { _, it -> it::class.simpleName ?: "result" },
                        ) { idx, item ->
                            when (item) {
                                is RemoteCatalogItem.Song -> LyvoraTrackRow(
                                    track = item.track,
                                    isActive = item.track.id == currentTrackId,
                                    isPlaying = isPlaying && item.track.id == currentTrackId,
                                    onClick = {
                                        onSubmitQuery(query)
                                        onPlayRemoteTrack(item.track, songsList)
                                    },
                                    onToggleFavorite = { onToggleFavorite(item.track) },
                                    onAddToPlaylist = { onAddToPlaylist(item.track) },
                                    modifier = Modifier.padding(horizontal = 14.dp),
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

            if (matchedLocalTracks.isNotEmpty()) {
                item(key = "loc_sr_hdr", contentType = "header") {
                    SectionHeader(title = "In Your Library (${matchedLocalTracks.size})")
                }
                items(
                    items = matchedLocalTracks,
                    key = { "loc_sr_${it.id}" },
                    contentType = { "local_track" },
                ) { track ->
                    LyvoraTrackRow(
                        track = track,
                        isActive = track.id == currentTrackId,
                        isPlaying = isPlaying && track.id == currentTrackId,
                        onClick = { onPlayLocalTrack(track, matchedLocalTracks) },
                        onToggleFavorite = { onToggleFavorite(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        modifier = Modifier.padding(horizontal = 14.dp),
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
        shape = LyvoraShapes.card,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = LyvoraSpacing.screenHorizontal),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RemoteArtworkImage(
                url = thumbnailUrl,
                contentDescription = title,
                shape = if (isCircle) CircleShape else LyvoraShapes.artworkSmall,
                targetSize = 96.dp,
                modifier = Modifier.size(50.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = "Open", tint = TextMuted)
        }
    }
}
