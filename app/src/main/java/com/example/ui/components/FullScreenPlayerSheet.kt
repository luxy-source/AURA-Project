package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.lyrics.LrcParser
import com.example.data.model.AudioQuality
import com.example.data.model.LyricsData
import com.example.data.model.RepeatMode as PlayerRepeatMode
import com.example.data.model.SleepTimerOption
import com.example.data.model.Track
import com.example.playback.PlaybackUiState
import com.example.ui.theme.AuraTheme
import com.example.ui.theme.GlassFillElevated
import com.example.ui.theme.GlassHairline
import com.example.ui.theme.GlassShadow
import com.example.ui.theme.LyvoraShapes
import com.example.ui.theme.LyvoraTextStyles
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VelvetRose

/**
 * Immersive LYVORA Black Liquid Glass full-screen player with deeply diffused ambient backdrop,
 * large crisp high-res artwork with track transition animations, synchronized lyrics toggle,
 * tactile transport controls, tabular timestamps, and full error/diagnostics controls preserved.
 */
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

    val themeAccent = AuraTheme.glass.palette.primary
    // Restrained low-saturation backdrop keeps #050505 Black Liquid Glass mood
    val artworkTintA = track.primaryColor
    val artworkTintB = track.secondaryColor

    AmbientGlowBackground(
        accentPrimary = artworkTintA,
        accentSecondary = artworkTintB,
        intensity = 0.28f,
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
            // Grabber bar
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .width(38.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.24f)),
            )

            // Top Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                GlassIconButton(
                    icon = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Collapse player",
                    onClick = onCollapse,
                    iconSize = 24.dp,
                    modifier = Modifier.testTag("player_collapse_button"),
                )

                // Playing | Lyrics Liquid Glass Segmented Control
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.07f))
                        .border(0.6.dp, GlassHairline, CircleShape)
                        .padding(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlayerModePill(
                        label = "Playing",
                        selected = !showLyrics,
                        onClick = { onToggleShowLyrics(false) },
                        testTag = "player_tab_artwork",
                    )
                    PlayerModePill(
                        label = "Lyrics",
                        selected = showLyrics,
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
                        containerColor = GlassFillElevated,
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

            // Centerpiece: Large Crisp Artwork OR Full Synchronized Lyrics
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                AnimatedContent(
                    targetState = showLyrics,
                    transitionSpec = {
                        (fadeIn(tween(220)) + scaleIn(initialScale = 0.97f)) togetherWith
                            (fadeOut(tween(180)) + scaleOut(targetScale = 0.97f))
                    },
                    label = "playerCenterMode",
                ) { lyricsVisible ->
                    if (lyricsVisible) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Compact track header inside Lyrics view
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TrackArtwork(
                                    track = track,
                                    shape = RoundedCornerShape(10.dp),
                                    targetSize = 96.dp,
                                    showBorder = true,
                                    modifier = Modifier.size(46.dp),
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = if (track.album.isNotBlank()) "${track.artist} · ${track.album}" else track.artist,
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
                                accentPrimary = themeAccent,
                                accentSecondary = TextPrimary,
                                onSeekTo = onSeekTo,
                                onImportLrc = onImportLyrics,
                                onEditLyrics = onEditLyrics,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else {
                        val artScale by animateFloatAsState(
                            targetValue = if (playbackState.isPlaying) 1.0f else 0.90f,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow),
                            label = "artScale",
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 26.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            AnimatedContent(
                                targetState = track,
                                transitionSpec = {
                                    (fadeIn(tween(260)) + scaleIn(initialScale = 0.95f)) togetherWith
                                        (fadeOut(tween(180)) + scaleOut(targetScale = 0.96f))
                                },
                                label = "heroArtworkSwap",
                                contentKey = { it.id },
                            ) { displayTrack ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.92f)
                                        .aspectRatio(1f)
                                        .scale(artScale)
                                        .shadow(
                                            elevation = if (playbackState.isPlaying) 36.dp else 16.dp,
                                            shape = LyvoraShapes.artworkHero,
                                            ambientColor = GlassShadow,
                                            spotColor = GlassShadow,
                                        )
                                        .clip(LyvoraShapes.artworkHero)
                                        .border(
                                            0.6.dp,
                                            Color.White.copy(alpha = 0.14f),
                                            LyvoraShapes.artworkHero,
                                        )
                                        .clickable { onToggleShowLyrics(true) },
                                ) {
                                    TrackArtwork(
                                        track = displayTrack,
                                        shape = LyvoraShapes.artworkHero,
                                        targetSize = 1080.dp,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }

                            Spacer(Modifier.height(18.dp))

                            // Live active lyric line preview when synced lyrics are attached
                            val activeLyricPreview = remember(lyricsData, playbackState.positionMs) {
                                if (lyricsData?.isSynchronized == true) {
                                    val idx = LrcParser.findActiveLineIndex(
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
                                    color = Color.White.copy(alpha = 0.065f),
                                    border = BorderStroke(0.6.dp, GlassHairline),
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lyrics,
                                            contentDescription = null,
                                            tint = TextSecondary,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Spacer(Modifier.width(7.dp))
                                        Text(
                                            text = activeLyricPreview,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextPrimary.copy(alpha = 0.90f),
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

            // Bottom Controls Section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 14.dp),
            ) {
                if (!showLyrics) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AnimatedContent(
                            targetState = track.id to Pair(track.title, track.artist),
                            transitionSpec = {
                                fadeIn(tween(220)) togetherWith fadeOut(tween(150))
                            },
                            label = "playerTrackMeta",
                            modifier = Modifier.weight(1f),
                        ) { (_, meta) ->
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = meta.first,
                                    style = MaterialTheme.typography.headlineLarge.copy(
                                        fontSize = 23.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = (-0.5).sp,
                                    ),
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = meta.second,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Normal,
                                    ),
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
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
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }

                    if (playbackState.isResolvingStream && playbackState.durationMs <= 0L) {
                        Spacer(Modifier.height(6.dp))
                        SkeletonPlayerMeta()
                    }

                    Spacer(Modifier.height(8.dp))
                }

                // Refined hairline scrub bar with tabular timestamps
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
                        thumbColor = TextPrimary,
                        activeTrackColor = TextPrimary,
                        inactiveTrackColor = Color.White.copy(alpha = 0.18f),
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
                        style = LyvoraTextStyles.tabularTimestamp,
                        color = TextSecondary,
                    )
                    Text(
                        text = formatDuration(duration),
                        style = LyvoraTextStyles.tabularTimestamp,
                        color = TextMuted,
                    )
                }

                if (playbackState.errorMessage != null) {
                    var isErrorExpanded by remember(playbackState.errorMessage) { mutableStateOf(false) }
                    Spacer(Modifier.height(8.dp))
                    LiquidGlassCard(
                        shape = RoundedCornerShape(16.dp),
                        tintColor = Color(0xCC221216),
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
                                    style = LyvoraTextStyles.eyebrow,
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
                                        TextButton(
                                            onClick = onOpenYouTubeSignIn,
                                            modifier = Modifier.testTag("player_error_signin_button"),
                                        ) {
                                            Text("Sign In", color = TextPrimary, style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                    TextButton(
                                        onClick = onRetry,
                                        modifier = Modifier.testTag("player_error_retry_button"),
                                    ) {
                                        Text("Retry", color = TextPrimary, style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                                Row {
                                    TextButton(
                                        onClick = onOpenDiagnostics,
                                        modifier = Modifier.testTag("player_error_debug_button"),
                                    ) {
                                        Text("Debug", color = TextSecondary, style = MaterialTheme.typography.labelMedium)
                                    }
                                    TextButton(
                                        onClick = onDismissError,
                                        modifier = Modifier.testTag("player_error_hide_button"),
                                    ) {
                                        Text("Hide", color = TextMuted, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Main Transport Row
                val playInteraction = remember { MutableInteractionSource() }
                val playPressed by playInteraction.collectIsPressedAsState()
                val playScale by animateFloatAsState(
                    targetValue = if (playPressed) 0.91f else 1f,
                    animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
                    label = "fullPlayScale",
                )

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
                            tint = if (playbackState.shuffleEnabled) themeAccent else TextMuted,
                            modifier = Modifier.size(22.dp),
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
                            modifier = Modifier.size(38.dp),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(70.dp)
                            .scale(playScale)
                            .shadow(
                                elevation = 20.dp,
                                shape = CircleShape,
                                ambientColor = GlassShadow,
                                spotColor = GlassShadow,
                            )
                            .clip(CircleShape)
                            .background(TextPrimary)
                            .testTag("player_play_pause_button")
                            .clickable(
                                interactionSource = playInteraction,
                                indication = androidx.compose.material3.ripple(color = ObsidianBlack),
                            ) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onTogglePlayPause()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (playbackState.isBuffering || playbackState.isResolvingStream) {
                            CircularProgressIndicator(
                                color = ObsidianBlack,
                                strokeWidth = 2.6.dp,
                                modifier = Modifier.size(28.dp),
                            )
                        } else {
                            Icon(
                                imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                                tint = ObsidianBlack,
                                modifier = Modifier.size(40.dp),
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
                            modifier = Modifier.size(38.dp),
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
                            tint = if (playbackState.repeatMode != PlayerRepeatMode.OFF) themeAccent else TextMuted,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Bottom Utility Row: EQ · Stream Quality Pill · Sleep Timer · Queue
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
                        color = Color.White.copy(alpha = 0.065f),
                        border = BorderStroke(0.6.dp, GlassHairline),
                    ) {
                        Text(
                            text = when {
                                playbackState.isResolvingStream -> "RESOLVING…"
                                playbackState.sleepTimerOption != SleepTimerOption.OFF ->
                                    "Sleep · ${
                                        if (playbackState.sleepTimerRemainingMs > 0L)
                                            formatDuration(playbackState.sleepTimerRemainingMs)
                                        else "End of track"
                                    }"
                                !playbackState.activeStreamBadge.isNullOrBlank() ->
                                    playbackState.activeStreamBadge
                                else -> audioQuality.bitrateBadge
                            },
                            style = LyvoraTextStyles.tabularTimestamp,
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
                                tint = if (playbackState.sleepTimerOption != SleepTimerOption.OFF) themeAccent else TextSecondary,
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
    onClick: () -> Unit,
    testTag: String,
) {
    val bg by animateColorAsState(
        targetValue = if (selected) Color.White.copy(alpha = 0.16f) else Color.Transparent,
        animationSpec = tween(200),
        label = "playerModeBg",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) TextPrimary else TextSecondary,
        animationSpec = tween(180),
        label = "playerModeFg",
    )

    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
            .clip(CircleShape)
            .background(bg)
            .then(
                if (selected) Modifier.border(0.5.dp, Color.White.copy(alpha = 0.12f), CircleShape) else Modifier,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = fg,
        )
    }
}
