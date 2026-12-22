package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AudioQuality
import com.example.data.model.LyricsData
import com.example.data.model.RepeatMode as PlayerRepeatMode
import com.example.data.model.SleepTimerOption
import com.example.data.model.Track
import com.example.playback.PlaybackUiState
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.SubtleCyan
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VelvetRose

@Composable
fun FullScreenPlayerSheet(
    playbackState: PlaybackUiState,
    lyricsData: LyricsData?,
    showLyrics: Boolean,
    autoScrollLyrics: Boolean,
    audioQuality: AudioQuality,
    onToggleShowLyrics: (Boolean) -> Unit,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onOpenQueue: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenAddToPlaylist: (Track) -> Unit,
    onImportLyrics: () -> Unit,
    onEditLyrics: () -> Unit,
    onRetry: () -> Unit = {},
    onDismissError: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
    isYouTubeSignedIn: Boolean = false,
    onOpenYouTubeSignIn: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val track = playbackState.currentTrack ?: return
    val haptics = LocalHapticFeedback.current
    var menuExpanded by remember { mutableStateOf(false) }

    BackHandler { onCollapse() }

    val accentA = track.primaryColor
    val accentB = track.secondaryColor

    AmbientGlowBackground(
        accentPrimary = accentA,
        accentSecondary = accentB,
        intensity = 0.72f,
        animated = playbackState.isPlaying,
        modifier = modifier.testTag("full_screen_player"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .widthIn(max = 560.dp)
                .align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                GlassIconButton(
                    icon = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Collapse player",
                    onClick = onCollapse,
                    iconSize = 26.dp,
                    modifier = Modifier.testTag("player_collapse_button"),
                )

                // Artwork | Lyrics Liquid Glass Segmented Switch
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                        .padding(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlayerModePill(
                        label = "Artwork",
                        selected = !showLyrics,
                        accent = accentA,
                        onClick = { onToggleShowLyrics(false) },
                        testTag = "player_tab_artwork",
                    )
                    PlayerModePill(
                        label = "Lyrics",
                        selected = showLyrics,
                        accent = accentB,
                        onClick = { onToggleShowLyrics(true) },
                        testTag = "player_tab_lyrics",
                    )
                }

                Box {
                    GlassIconButton(
                        icon = Icons.Rounded.MoreHoriz,
                        contentDescription = "More track options",
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("player_more_button"),
                    )
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = DeepCharcoal.copy(alpha = 0.96f),
                    ) {
                        DropdownMenuItem(
                            text = { Text("Add to playlist", color = TextPrimary) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null, tint = TextSecondary) },
                            onClick = {
                                menuExpanded = false
                                onOpenAddToPlaylist(track)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Equalizer", color = TextPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.Equalizer, null, tint = TextSecondary) },
                            onClick = {
                                menuExpanded = false
                                onOpenEqualizer()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Sleep timer", color = TextPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.Bedtime, null, tint = TextSecondary) },
                            onClick = {
                                menuExpanded = false
                                onOpenSleepTimer()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Import .LRC lyrics", color = TextPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.Lyrics, null, tint = TextSecondary) },
                            onClick = {
                                menuExpanded = false
                                onImportLyrics()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Edit lyrics", color = TextPrimary) },
                            leadingIcon = { Icon(Icons.Rounded.GraphicEq, null, tint = TextSecondary) },
                            onClick = {
                                menuExpanded = false
                                onEditLyrics()
                            },
                        )
                    }
                }
            }

            // Center Area: Artwork Showcase OR Real-Time Synchronized Lyrics View
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                AnimatedContent(
                    targetState = showLyrics,
                    transitionSpec = {
                        (fadeIn(tween(260)) + scaleIn(initialScale = 0.96f)) togetherWith
                            (fadeOut(tween(220)) + scaleOut(targetScale = 0.96f))
                    },
                    label = "playerCenterMode",
                ) { lyricsVisible ->
                    if (lyricsVisible) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Compact header strip in lyrics view
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TrackArtwork(
                                    track = track,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .size(46.dp)
                                        .border(0.8.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(12.dp)),
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${track.artist} · ${track.album}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleFavorite(track)
                                    },
                                ) {
                                    Icon(
                                        imageVector = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                        contentDescription = "Toggle favorite",
                                        tint = if (track.isFavorite) VelvetRose else TextSecondary,
                                    )
                                }
                            }

                            SynchronizedLyricsView(
                                lyricsData = lyricsData,
                                positionMs = playbackState.positionMs,
                                durationMs = playbackState.durationMs,
                                autoScrollEnabled = autoScrollLyrics,
                                accentPrimary = accentA,
                                accentSecondary = accentB,
                                onSeekTo = onSeekTo,
                                onImportLrc = onImportLyrics,
                                onEditLyrics = onEditLyrics,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else {
                        // Artwork Mode with Animated Rotating Halo & Breathing Scale
                        val artScale by animateFloatAsState(
                            targetValue = if (playbackState.isPlaying) 1.0f else 0.90f,
                            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow),
                            label = "artScale",
                        )
                        val spinAngle = if (playbackState.isPlaying) {
                            val inf = rememberInfiniteTransition(label = "vinylSpin")
                            val deg by inf.animateFloat(
                                initialValue = 0f,
                                targetValue = 360f,
                                animationSpec = infiniteRepeatable(tween(26_000, easing = LinearEasing), RepeatMode.Restart),
                                label = "spinDeg",
                            )
                            deg
                        } else {
                            0f
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 28.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.86f)
                                    .aspectRatio(1f)
                                    .scale(artScale),
                                contentAlignment = Alignment.Center,
                            ) {
                                // Subtle rotating refraction aura ring
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .rotate(spinAngle),
                                ) {
                                    val r = size.minDimension / 2f
                                    drawCircle(
                                        brush = Brush.sweepGradient(
                                            listOf(
                                                accentA.copy(alpha = 0.55f),
                                                Color.Transparent,
                                                accentB.copy(alpha = 0.50f),
                                                Color.Transparent,
                                                accentA.copy(alpha = 0.55f),
                                            ),
                                        ),
                                        radius = r,
                                        style = Stroke(width = 3.dp.toPx()),
                                    )
                                    drawCircle(
                                        color = Color.White.copy(alpha = 0.14f),
                                        radius = r * 0.93f,
                                        style = Stroke(width = 0.8.dp.toPx()),
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxSize(0.88f)
                                        .shadow(
                                            elevation = 36.dp,
                                            shape = RoundedCornerShape(32.dp),
                                            ambientColor = accentA.copy(alpha = 0.65f),
                                            spotColor = accentB.copy(alpha = 0.55f),
                                        )
                                        .clip(RoundedCornerShape(32.dp))
                                        .border(
                                            1.2.dp,
                                            Brush.linearGradient(
                                                listOf(
                                                    Color.White.copy(alpha = 0.42f),
                                                    Color.White.copy(alpha = 0.08f),
                                                    accentB.copy(alpha = 0.35f),
                                                ),
                                            ),
                                            RoundedCornerShape(32.dp),
                                        )
                                        .clickable { onToggleShowLyrics(true) },
                                ) {
                                    TrackArtwork(
                                        track = track,
                                        shape = RoundedCornerShape(32.dp),
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }

                            Spacer(Modifier.height(14.dp))

                            // Live single-line synced lyrics preview pill
                            val activeLyricPreview = remember(lyricsData, playbackState.positionMs) {
                                if (lyricsData?.isSynchronized == true) {
                                    val idx = com.example.data.lyrics.LrcParser.findActiveLineIndex(
                                        lyricsData.lines,
                                        playbackState.positionMs,
                                    )
                                    lyricsData.lines.getOrNull(idx)?.text
                                } else {
                                    null
                                }
                            }
                            if (!activeLyricPreview.isNullOrBlank()) {
                                Surface(
                                    onClick = { onToggleShowLyrics(true) },
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.07f),
                                    border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.14f)),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lyrics,
                                            contentDescription = null,
                                            tint = accentB,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = activeLyricPreview,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextPrimary.copy(alpha = 0.9f),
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

            // Bottom Persistent Player Controls (kept crisp & reachable in both Artwork and Lyrics modes)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 12.dp),
            ) {
                if (!showLyrics) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.headlineLarge,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "${track.artist} · ${track.album}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleFavorite(track)
                            },
                            modifier = Modifier.testTag("player_favorite_button"),
                        ) {
                            Icon(
                                imageVector = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = "Toggle favorite",
                                tint = if (track.isFavorite) VelvetRose else TextSecondary,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                // Seek Bar
                var isDragging by remember { mutableStateOf(false) }
                var dragValue by remember { mutableFloatStateOf(0f) }
                val duration = playbackState.durationMs.coerceAtLeast(1L)
                val currentProgress = (playbackState.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                val sliderValue = if (isDragging) dragValue else currentProgress

                Slider(
                    value = sliderValue,
                    onValueChange = {
                        isDragging = true
                        dragValue = it
                    },
                    onValueChangeFinished = {
                        onSeekTo((dragValue * duration).toLong())
                        isDragging = false
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = accentB,
                        inactiveTrackColor = Color.White.copy(alpha = 0.16f),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("player_seek_slider"),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = formatDuration(if (isDragging) (dragValue * duration).toLong() else playbackState.positionMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                    )
                    Text(
                        text = formatDuration(duration),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextTertiary,
                    )
                }

                if (playbackState.errorMessage != null) {
                    var isErrorExpanded by remember(playbackState.errorMessage) { mutableStateOf(false) }
                    Spacer(Modifier.height(8.dp))
                    LiquidGlassCard(
                        shape = RoundedCornerShape(16.dp),
                        tintColor = VelvetRose.copy(alpha = 0.22f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("player_error_card"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clickable { isErrorExpanded = !isErrorExpanded }
                                    .testTag("player_error_details_toggle"),
                            ) {
                                Text(
                                    text = playbackState.errorStage?.uppercase() ?: "PLAYBACK ERROR",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = VelvetRose,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = playbackState.errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                    maxLines = if (isErrorExpanded) 10 else 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Row {
                                    if (playbackState.errorStage == "Authentication Required" && !isYouTubeSignedIn) {
                                        androidx.compose.material3.TextButton(
                                            onClick = onOpenYouTubeSignIn,
                                            modifier = Modifier.testTag("player_error_signin_button"),
                                        ) {
                                            Text("Sign In", color = SubtleCyan, style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                    androidx.compose.material3.TextButton(
                                        onClick = onRetry,
                                        modifier = Modifier.testTag("player_error_retry_button"),
                                    ) {
                                        Text("Retry", color = Color.White, style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                                Row {
                                    androidx.compose.material3.TextButton(
                                        onClick = onOpenDiagnostics,
                                        modifier = Modifier.testTag("player_error_debug_button"),
                                    ) {
                                        Text("Debug", color = SubtleCyan, style = MaterialTheme.typography.labelMedium)
                                    }
                                    androidx.compose.material3.TextButton(
                                        onClick = onDismissError,
                                        modifier = Modifier.testTag("player_error_hide_button"),
                                    ) {
                                        Text("Hide", color = TextSecondary, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Main Transport Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleShuffle()
                        },
                        modifier = Modifier.testTag("player_shuffle_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = "Toggle shuffle",
                            tint = if (playbackState.shuffleEnabled) accentB else TextTertiary,
                            modifier = Modifier.size(23.dp),
                        )
                    }

                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPrevious()
                        },
                        modifier = Modifier.testTag("player_previous_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous track",
                            tint = TextPrimary,
                            modifier = Modifier.size(34.dp),
                        )
                    }

                    // Primary luminous play/pause button
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .shadow(
                                elevation = 24.dp,
                                shape = CircleShape,
                                ambientColor = accentA.copy(alpha = 0.7f),
                                spotColor = accentB.copy(alpha = 0.6f),
                            )
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(Color.White, Color(0xFFE9EEFF)),
                                ),
                            )
                            .testTag("player_play_pause_button")
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onTogglePlayPause()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (playbackState.isBuffering || playbackState.isResolvingStream) {
                            CircularProgressIndicator(
                                color = Color(0xFF08090D),
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(28.dp),
                            )
                        } else {
                            Icon(
                                imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                                tint = Color(0xFF08090D),
                                modifier = Modifier.size(38.dp),
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onNext()
                        },
                        modifier = Modifier.testTag("player_next_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next track",
                            tint = TextPrimary,
                            modifier = Modifier.size(34.dp),
                        )
                    }

                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCycleRepeat()
                        },
                        modifier = Modifier.testTag("player_repeat_button"),
                    ) {
                        Icon(
                            imageVector = if (playbackState.repeatMode == PlayerRepeatMode.ONE) {
                                Icons.Rounded.RepeatOne
                            } else {
                                Icons.Rounded.Repeat
                            },
                            contentDescription = "Cycle repeat mode",
                            tint = if (playbackState.repeatMode != PlayerRepeatMode.OFF) accentB else TextTertiary,
                            modifier = Modifier.size(23.dp),
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Bottom Utility Bar: Quality badge · Equalizer · Sleep Timer · Queue
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onOpenEqualizer,
                        modifier = Modifier.testTag("player_eq_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Equalizer,
                            contentDescription = "Open equalizer",
                            tint = TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.08f),
                        border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.14f)),
                    ) {
                        Text(
                            text = when {
                                playbackState.isResolvingStream -> "RESOLVING STREAM…"
                                playbackState.sleepTimerOption != SleepTimerOption.OFF ->
                                    "Sleep · ${
                                        if (playbackState.sleepTimerRemainingMs > 0L)
                                            formatDuration(playbackState.sleepTimerRemainingMs)
                                        else "End of track"
                                    }"
                                !playbackState.activeStreamBadge.isNullOrBlank() ->
                                    "YT MUSIC · ${playbackState.activeStreamBadge}"
                                else -> audioQuality.bitrateBadge
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }

                    Row {
                        IconButton(
                            onClick = onOpenSleepTimer,
                            modifier = Modifier.testTag("player_sleep_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bedtime,
                                contentDescription = "Open sleep timer",
                                tint = if (playbackState.sleepTimerOption != SleepTimerOption.OFF) accentB else TextSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = onOpenQueue,
                            modifier = Modifier.testTag("player_queue_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                contentDescription = "Open queue",
                                tint = TextSecondary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerModePill(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    testTag: String,
) {
    Box(
        modifier = Modifier
            .testTag(testTag)
            .clip(CircleShape)
            .background(if (selected) accent.copy(alpha = 0.34f) else Color.Transparent)
            .then(
                if (selected) Modifier.border(0.7.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                else Modifier,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) TextPrimary else TextSecondary,
        )
    }
}
