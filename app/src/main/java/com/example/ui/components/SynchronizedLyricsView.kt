package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.lyrics.LrcParser
import com.example.data.model.LyricLine
import com.example.data.model.LyricsData
import com.example.ui.theme.GlassHairline
import com.example.ui.theme.LyvoraTextStyles
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val AUTO_RESUME_SCROLL_DELAY_MS = 3500L

/**
 * LYVORA Black Liquid Glass synchronized lyrics view.
 *
 * Sync & visual guarantees:
 * - Strictly synchronizes line-level LRC timestamps parsed by [LrcParser] against ExoPlayer's
 *   live playback position. Never fabricates word-level timestamps.
 * - Keeps all lines razor-sharp (zero Modifier.blur on text) at 60 FPS using crisp opacity,
 *   weight, and subtle spring scale hierarchy.
 * - Positions the active line around 36–40% from the top of the viewport dynamically.
 * - Pauses auto-scroll on manual browsing, auto-resumes after 3.5 seconds of inactivity,
 *   and offers a floating "Back to Current" pill for instant snap-back.
 * - Tapping any timestamped line seeks directly to that line's start time.
 */
@Composable
fun SynchronizedLyricsView(
    lyricsData: LyricsData?,
    positionMs: Long,
    durationMs: Long,
    autoScrollEnabled: Boolean,
    accentPrimary: Color,
    accentSecondary: Color,
    onSeekTo: (Long) -> Unit,
    onImportLrc: () -> Unit,
    onEditLyrics: () -> Unit,
    isLoading: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val density = LocalDensity.current

    var userBrowsing by remember(lyricsData?.trackId) { mutableStateOf(false) }
    var lastAutoScrollAt by remember { mutableLongStateOf(0L) }
    var lastManualInteractionAt by remember { mutableLongStateOf(0L) }

    val activeIndex by remember(lyricsData, positionMs) {
        derivedStateOf {
            if (lyricsData != null && lyricsData.isSynchronized) {
                LrcParser.findActiveLineIndex(lyricsData.lines, positionMs)
            } else {
                -1
            }
        }
    }

    val activeLineProgress by remember(lyricsData, activeIndex, positionMs, durationMs) {
        derivedStateOf {
            if (lyricsData != null && lyricsData.isSynchronized && activeIndex >= 0) {
                LrcParser.lineProgress(lyricsData.lines, activeIndex, positionMs, durationMs)
            } else {
                0f
            }
        }
    }

    // Pause auto-scroll immediately when the listener manually scrolls
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            val now = System.currentTimeMillis()
            if (now - lastAutoScrollAt > 550L) {
                userBrowsing = true
                lastManualInteractionAt = now
            }
        }
    }

    // Auto-resume auto-scroll ~3.5s after manual browsing stops
    LaunchedEffect(userBrowsing, lastManualInteractionAt, listState.isScrollInProgress, autoScrollEnabled) {
        if (userBrowsing && autoScrollEnabled && !listState.isScrollInProgress) {
            delay(AUTO_RESUME_SCROLL_DELAY_MS)
            userBrowsing = false
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Minimal metadata & actions bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val badgeText = when {
                isLoading -> "LOADING"
                lyricsData == null || lyricsData.lines.isEmpty() -> "NO LYRICS"
                lyricsData.isSynchronized -> "SYNCED · ${lyricsData.sourceLabel}"
                else -> "STATIC LYRICS"
            }
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.065f))
                    .border(0.6.dp, GlassHairline, CircleShape)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (lyricsData?.isSynchronized == true) Icons.Rounded.GraphicEq else Icons.Rounded.Lyrics,
                    contentDescription = null,
                    tint = if (lyricsData?.isSynchronized == true) TextPrimary else TextSecondary,
                    modifier = Modifier.size(12.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = badgeText.uppercase(),
                    style = LyvoraTextStyles.eyebrow.copy(letterSpacing = 1.1.sp),
                    color = if (lyricsData?.isSynchronized == true) TextPrimary else TextSecondary,
                    maxLines = 1,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    onClick = onImportLrc,
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.065f),
                    border = BorderStroke(0.6.dp, GlassHairline),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("lyrics_import_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FileUpload,
                            contentDescription = "Import LRC file",
                            tint = TextPrimary,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = ".LRC",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary,
                        )
                    }
                }

                Surface(
                    onClick = onEditLyrics,
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.065f),
                    border = BorderStroke(0.6.dp, GlassHairline),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("lyrics_edit_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit lyrics",
                            tint = TextPrimary,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Edit",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary,
                        )
                    }
                }
            }
        }

        // Viewport-aware lyrics canvas with smooth top/bottom vertical fade masks
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val viewportHeight = maxHeight
            // Anchor active line ~38% down from viewport top dynamically across form factors
            val anchorOffsetPx = remember(viewportHeight, density) {
                with(density) { (viewportHeight * 0.36f).roundToPx() }
            }
            val topPadding = remember(viewportHeight) {
                (viewportHeight * 0.30f).coerceIn(64.dp, 160.dp)
            }
            val bottomPadding = remember(viewportHeight) {
                (viewportHeight * 0.45f).coerceIn(120.dp, 240.dp)
            }

            LaunchedEffect(activeIndex, autoScrollEnabled, userBrowsing, lyricsData?.trackId, anchorOffsetPx) {
                if (lyricsData?.isSynchronized == true &&
                    autoScrollEnabled &&
                    !userBrowsing &&
                    activeIndex >= 0
                ) {
                    lastAutoScrollAt = System.currentTimeMillis()
                    listState.animateScrollToItem(
                        index = activeIndex,
                        scrollOffset = -anchorOffsetPx,
                    )
                }
            }

            when {
                isLoading -> {
                    SkeletonLyricsLines(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                    )
                }

                lyricsData == null || lyricsData.lines.isEmpty() -> {
                    GlassEmptyState(
                        icon = Icons.Rounded.Lyrics,
                        title = "No lyrics attached",
                        subtitle = "Import a timestamped .lrc file or paste plain lyrics to follow along during playback.",
                        actionLabel = "Add Lyrics",
                        onAction = onEditLyrics,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                else -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(
                            start = 24.dp,
                            end = 24.dp,
                            top = if (lyricsData.isSynchronized) topPadding else 20.dp,
                            bottom = if (lyricsData.isSynchronized) bottomPadding else 64.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(if (lyricsData.isSynchronized) 22.dp else 14.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("synchronized_lyrics_list")
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        0.11f to Color.Black,
                                        0.86f to Color.Black,
                                        1f to Color.Transparent,
                                    ),
                                    blendMode = BlendMode.DstIn,
                                )
                            },
                    ) {
                        itemsIndexed(
                            items = lyricsData.lines,
                            key = { idx, line -> "${lyricsData.trackId}_${idx}_${line.timestampMs ?: -1}" },
                            contentType = { _, line ->
                                when {
                                    !lyricsData.isSynchronized -> "static_line"
                                    line.isInstrumental -> "instrumental_line"
                                    else -> "synced_line"
                                }
                            },
                        ) { index, line ->
                            if (lyricsData.isSynchronized) {
                                SyncedLyricLineRow(
                                    line = line,
                                    distance = if (activeIndex >= 0) abs(index - activeIndex) else index.coerceAtMost(4),
                                    isActive = index == activeIndex,
                                    isPast = activeIndex >= 0 && index < activeIndex,
                                    activeLineProgress = if (index == activeIndex) activeLineProgress else 0f,
                                    accentColor = accentPrimary,
                                    onTap = {
                                        line.timestampMs?.let { ts ->
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            userBrowsing = false
                                            lastAutoScrollAt = System.currentTimeMillis()
                                            onSeekTo(ts)
                                        }
                                    },
                                )
                            } else {
                                StaticLyricLineRow(line = line)
                            }
                        }
                    }

                    // Floating "Back to Current" glass pill while manually browsing
                    androidx.compose.animation.AnimatedVisibility(
                        visible = lyricsData.isSynchronized && userBrowsing && activeIndex >= 0,
                        enter = fadeIn(tween(180)) + slideInVertically { it / 2 },
                        exit = fadeOut(tween(160)) + slideOutVertically { it / 2 },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 16.dp),
                    ) {
                        Surface(
                            onClick = {
                                userBrowsing = false
                                lastAutoScrollAt = System.currentTimeMillis()
                                scope.launch {
                                    listState.animateScrollToItem(
                                        index = activeIndex.coerceAtLeast(0),
                                        scrollOffset = -anchorOffsetPx,
                                    )
                                }
                            },
                            shape = CircleShape,
                            color = TextPrimary,
                            shadowElevation = 14.dp,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("lyrics_sync_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MyLocation,
                                    contentDescription = "Back to current lyric line",
                                    tint = ObsidianBlack,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Back to Current",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = ObsidianBlack,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncedLyricLineRow(
    line: LyricLine,
    distance: Int,
    isActive: Boolean,
    isPast: Boolean,
    activeLineProgress: Float,
    accentColor: Color,
    onTap: () -> Unit,
) {
    val targetAlpha = when {
        isActive -> 1f
        isPast -> (0.34f - distance * 0.06f).coerceAtLeast(0.18f)
        distance == 1 -> 0.56f
        distance == 2 -> 0.36f
        else -> 0.22f
    }

    val animatedAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = 300),
        label = "lyricAlpha",
    )
    val animatedScale by animateFloatAsState(
        targetValue = if (isActive) 1.02f else 0.96f,
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = 0.85f),
        label = "lyricScale",
    )
    val textColor by animateColorAsState(
        targetValue = when {
            isActive -> TextPrimary
            isPast -> TextSecondary
            else -> Color.White.copy(alpha = 0.92f)
        },
        animationSpec = tween(durationMillis = 260),
        label = "lyricColor",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = line.timestampMs != null, onClick = onTap)
            .padding(horizontal = 4.dp, vertical = if (line.isInstrumental) 4.dp else 6.dp),
    ) {
        Text(
            text = line.text,
            style = if (isActive) LyvoraTextStyles.activeLyric else LyvoraTextStyles.inactiveLyric.copy(
                fontSize = if (line.isInstrumental) 19.sp else 22.sp,
            ),
            color = textColor,
            textAlign = if (line.isInstrumental) TextAlign.Center else TextAlign.Start,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = animatedScale
                    scaleY = animatedScale
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    alpha = animatedAlpha
                },
        )

        // Subtle line-window progress bar (strictly line-level LRC progress, NOT fake word-level sync)
        AnimatedVisibility(
            visible = isActive && line.timestampMs != null,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180)),
        ) {
            Row(
                modifier = Modifier.padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(2.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(activeLineProgress.coerceIn(0.05f, 1f))
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(accentColor),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = formatDuration(line.timestampMs ?: 0L),
                    style = LyvoraTextStyles.tabularTimestamp,
                    color = TextMuted,
                )
            }
        }
    }
}

@Composable
private fun StaticLyricLineRow(line: LyricLine) {
    if (line.isInstrumental || line.text.isBlank()) {
        Spacer(Modifier.height(10.dp))
        return
    }
    Text(
        text = line.text,
        style = LyvoraTextStyles.staticLyric,
        color = TextPrimary.copy(alpha = 0.86f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
    )
}
