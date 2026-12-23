package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.playback.PlaybackUiState
import com.example.ui.theme.AuraTheme
import com.example.ui.theme.GlassShadow
import com.example.ui.theme.LyvoraShapes
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Floating Black Liquid Glass mini-player pill hovering smoothly above the navigation bar.
 * Displays crisp high-res artwork, live track metadata with transition, waveform indicator,
 * synced lyrics shortcut, play/pause, next, and a hairline playback progress line.
 */
@Composable
fun FloatingMiniPlayer(
    playbackState: PlaybackUiState,
    onExpand: () -> Unit,
    onOpenLyrics: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val track = playbackState.currentTrack
    val progress = if (playbackState.durationMs > 0L) {
        (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val glass = AuraTheme.glass
    val accent = glass.palette.primary
    val borderBrush = Brush.verticalGradient(
        colors = listOf(glass.borderHighlight, glass.borderSubtle),
    )
    val specularBrush = Brush.verticalGradient(
        colors = listOf(glass.topSpecular.copy(alpha = glass.topSpecular.alpha * 1.15f), Color.Transparent),
    )

    AnimatedVisibility(
        visible = track != null,
        enter = slideInVertically(tween(260)) { it / 2 } + fadeIn(tween(220)),
        exit = slideOutVertically(tween(220)) { it / 2 } + fadeOut(tween(180)),
        modifier = modifier,
    ) {
        if (track == null) return@AnimatedVisibility

        val playInteraction = remember { MutableInteractionSource() }
        val playPressed by playInteraction.collectIsPressedAsState()
        val playScale by animateFloatAsState(
            targetValue = if (playPressed) 0.88f else 1f,
            animationSpec = spring(stiffness = Spring.StiffnessMedium),
            label = "miniPlayScale",
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .shadow(
                        elevation = 20.dp,
                        shape = LyvoraShapes.miniPlayer,
                        ambientColor = GlassShadow,
                        spotColor = GlassShadow,
                    )
                    .clip(LyvoraShapes.miniPlayer)
                    .background(glass.surfaceFillElevated)
                    .background(specularBrush)
                    .border(
                        border = BorderStroke(0.6.dp, borderBrush),
                        shape = LyvoraShapes.miniPlayer,
                    )
                    .testTag("mini_player_bar")
                    .clickable(onClick = onExpand),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TrackArtwork(
                            track = track,
                            shape = RoundedCornerShape(14.dp),
                            targetSize = 96.dp,
                            showBorder = true,
                            modifier = Modifier.size(44.dp),
                        )

                        Spacer(Modifier.width(12.dp))

                        AnimatedContent(
                            targetState = track.id to Pair(track.title, track.artist),
                            transitionSpec = {
                                fadeIn(tween(200)) togetherWith fadeOut(tween(150))
                            },
                            label = "miniTrackMeta",
                            modifier = Modifier.weight(1f),
                        ) { (_, meta) ->
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = meta.first,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(1.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (playbackState.isResolvingStream) {
                                        Text(
                                            text = "Resolving stream…",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = accent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    } else {
                                        if (playbackState.isPlaying) {
                                            AnimatedWaveformBars(
                                                isPlaying = true,
                                                color = accent,
                                                modifier = Modifier.padding(end = 6.dp),
                                            )
                                        }
                                        Text(
                                            text = meta.second,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }

                        IconButton(
                            onClick = onOpenLyrics,
                            modifier = Modifier.testTag("mini_lyrics_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lyrics,
                                contentDescription = "Open synchronized lyrics",
                                tint = if (track.hasSyncedLyrics) TextPrimary else TextSecondary,
                                modifier = Modifier.size(19.dp),
                            )
                        }

                        IconButton(
                            onClick = onTogglePlayPause,
                            interactionSource = playInteraction,
                            modifier = Modifier
                                .scale(playScale)
                                .testTag("mini_play_pause_button"),
                        ) {
                            if (playbackState.isResolvingStream || playbackState.isBuffering) {
                                CircularProgressIndicator(
                                    color = TextPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                                    tint = TextPrimary,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }

                        IconButton(
                            onClick = onNext,
                            modifier = Modifier.testTag("mini_next_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "Next track",
                                tint = TextPrimary,
                                modifier = Modifier.size(25.dp),
                            )
                        }
                    }

                    // Hairline progress indicator inset cleanly within capsule corners
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp)
                            .padding(bottom = 5.dp)
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.09f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .height(2.dp)
                                .clip(CircleShape)
                                .background(TextPrimary.copy(alpha = 0.88f)),
                        )
                    }
                }
            }
        }
    }
}
