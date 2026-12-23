package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Track
import com.example.ui.theme.AuraTheme
import com.example.ui.theme.GlassFillElevated
import com.example.ui.theme.GlassHairline
import com.example.ui.theme.LyvoraShapes
import com.example.ui.theme.LyvoraTextStyles
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VelvetRose

/**
 * Shared consistent LYVORA TrackRow layout:
 * [Track Number / Playing Indicator] [Artwork] [Title / Artist] [Duration] [More Actions]
 *
 * Narrow-screen safe: title/artist column uses Modifier.weight(1f) with maxLines = 1 & Ellipsis
 * so duration and overflow menu never clip.
 */
@Composable
fun LyvoraTrackRow(
    track: Track,
    isActive: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trackNumber: Int? = null,
    onToggleFavorite: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
) {
    val accent = AuraTheme.glass.palette.primary
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (isActive) Color.White.copy(alpha = 0.065f) else Color.Transparent,
            )
            .clickable(onClick = onClick)
            .padding(start = 6.dp, end = 0.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Optional Track Number / Active Waveform column
        if (trackNumber != null) {
            Box(
                modifier = Modifier.width(26.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (isActive) {
                    AnimatedWaveformBars(
                        isPlaying = isPlaying,
                        color = accent,
                    )
                } else {
                    Text(
                        text = trackNumber.toString(),
                        style = LyvoraTextStyles.tabularTrackNumber,
                        color = TextMuted,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
        }

        // Artwork with subtle active indicator overlay when no trackNumber column is shown
        Box(contentAlignment = Alignment.Center) {
            TrackArtwork(
                track = track,
                shape = LyvoraShapes.artworkSmall,
                targetSize = 96.dp,
                showBorder = true,
                modifier = Modifier.size(48.dp),
            )
            if (isActive && trackNumber == null) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(LyvoraShapes.artworkSmall)
                        .background(Color.Black.copy(alpha = 0.62f)),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedWaveformBars(isPlaying = isPlaying, color = accent)
                }
            }
        }

        Spacer(Modifier.width(12.dp))

        // Flexible Title + Artist (never pushes duration or overflow off-screen)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                ),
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
                        tint = TextMuted,
                        modifier = Modifier
                            .size(11.dp)
                            .padding(end = 3.dp),
                    )
                }
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Tabular Duration
        if (track.durationMs > 0L) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = formatDuration(track.durationMs),
                style = LyvoraTextStyles.tabularDuration,
                color = TextMuted,
                maxLines = 1,
            )
        }

        // Overflow More Actions menu (48dp touch target)
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More actions for ${track.title}",
                    tint = TextSecondary,
                    modifier = Modifier.size(19.dp),
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = GlassFillElevated,
            ) {
                DropdownMenuItem(
                    text = { Text("Play", color = TextPrimary) },
                    leadingIcon = { Icon(Icons.Rounded.PlayArrow, null, tint = TextSecondary) },
                    onClick = {
                        menuExpanded = false
                        onClick()
                    },
                )
                if (onToggleFavorite != null) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (track.isFavorite) "Remove from Favorites" else "Add to Favorites",
                                color = TextPrimary,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                if (track.isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                null,
                                tint = if (track.isFavorite) VelvetRose else TextSecondary,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onToggleFavorite()
                        },
                    )
                }
                if (onAddToPlaylist != null) {
                    DropdownMenuItem(
                        text = { Text("Add to playlist", color = TextPrimary) },
                        leadingIcon = {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null, tint = TextSecondary)
                        },
                        onClick = {
                            menuExpanded = false
                            onAddToPlaylist()
                        },
                    )
                }
                if (onMoveUp != null) {
                    DropdownMenuItem(
                        text = { Text("Move up", color = TextPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.ArrowUpward, null, tint = TextSecondary) },
                        onClick = {
                            menuExpanded = false
                            onMoveUp()
                        },
                    )
                }
                if (onMoveDown != null) {
                    DropdownMenuItem(
                        text = { Text("Move down", color = TextPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.ArrowDownward, null, tint = TextSecondary) },
                        onClick = {
                            menuExpanded = false
                            onMoveDown()
                        },
                    )
                }
                if (onRemoveFromPlaylist != null) {
                    DropdownMenuItem(
                        text = { Text("Remove from playlist", color = VelvetRose) },
                        leadingIcon = {
                            Icon(Icons.Rounded.RemoveCircleOutline, null, tint = VelvetRose)
                        },
                        onClick = {
                            menuExpanded = false
                            onRemoveFromPlaylist()
                        },
                    )
                }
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
            text = title,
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
                color = TextSecondary,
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
fun GlassSectionDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .height(0.6.dp)
            .background(GlassHairline),
    )
}
