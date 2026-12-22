package com.example.ui.components

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.ui.draw.blur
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
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VoidBlack
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * LYVORA immersive synchronized lyrics view modeled after Apple Music's typography-first design.
 *
 * Sync accuracy guarantee:
 * - Synchronizes strictly to real LRC line timestamps parsed by [LrcParser] against ExoPlayer's
 *   live playback position.
 * - Never fabricates fake word-level sweeps when only line-level timestamps exist: the active line
 *   illuminates cleanly as a complete line in bright soft white with gentle spring scale, while
 *   surrounding lines softly fade and blur for effortless reading depth.
 * - Manual scrolling immediately pauses auto-follow and surfaces a floating "Sync" pill.
 * - Tapping any timestamped line seeks directly to that line's start timestamp.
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
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val density = LocalDensity.current

    var userBrowsing by remember(lyricsData?.trackId) { mutableStateOf(false) }
    var lastAutoScrollAt by remember { mutableLongStateOf(0L) }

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

    // Yield auto-scroll immediately when the listener scrolls manually
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            val now = System.currentTimeMillis()
            if (now - lastAutoScrollAt > 550L) {
                userBrowsing = true
            }
        }
    }

    // Smooth auto-scroll placing the active line in the comfortable upper-center reading zone
    val centerOffsetPx = with(density) { (-98).dp.roundToPx() }
    LaunchedEffect(activeIndex, autoScrollEnabled, userBrowsing, lyricsData?.trackId) {
        if (lyricsData?.isSynchronized == true &&
            autoScrollEnabled &&
            !userBrowsing &&
            activeIndex >= 0
        ) {
            lastAutoScrollAt = System.currentTimeMillis()
            listState.animateScrollToItem(
                index = activeIndex,
                scrollOffset = centerOffsetPx,
            )
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Subtle metadata row: Sync source badge + .LRC / Edit controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val badgeText = when {
                lyricsData == null || lyricsData.lines.isEmpty() -> "No Lyrics"
                lyricsData.isSynchronized -> "SYNCED · ${lyricsData.sourceLabel}"
                else -> "STATIC LYRICS"
            }
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.07f))
                    .border(0.6.dp, Color.White.copy(alpha = 0.11f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (lyricsData?.isSynchronized == true) Icons.Rounded.GraphicEq else Icons.Rounded.Lyrics,
                    contentDescription = null,
                    tint = if (lyricsData?.isSynchronized == true) TextPrimary else TextSecondary,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = badgeText.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (lyricsData?.isSynchronized == true) TextPrimary else TextSecondary,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    onClick = onImportLrc,
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.07f),
                    border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.12f)),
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
                    color = Color.White.copy(alpha = 0.07f),
                    border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.12f)),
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

        // Main lyrics viewport with smooth top/bottom feathered fade
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            if (lyricsData == null || lyricsData.lines.isEmpty()) {
                GlassEmptyState(
                    icon = Icons.Rounded.Lyrics,
                    title = "No lyrics attached",
                    subtitle = "Import a timestamped .lrc file or paste plain lyrics to follow along during playback.",
                    actionLabel = "Add Lyrics",
                    onAction = onEditLyrics,
                    modifier = Modifier.align(Alignment.Center),
                )
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(
                        start = 24.dp,
                        end = 24.dp,
                        top = 124.dp,
                        bottom = 180.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(if (lyricsData.isSynchronized) 24.dp else 16.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("synchronized_lyrics_list")
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.12f to Color.Black,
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

                // Floating "Sync" pill when manually browsing away from active line
                androidx.compose.animation.AnimatedVisibility(
                    visible = lyricsData.isSynchronized && userBrowsing && activeIndex >= 0,
                    enter = fadeIn() + slideInVertically { it / 2 },
                    exit = fadeOut() + slideOutVertically { it / 2 },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp),
                ) {
                    Surface(
                        onClick = {
                            userBrowsing = false
                            lastAutoScrollAt = System.currentTimeMillis()
                            scope.launch {
                                listState.animateScrollToItem(
                                    index = activeIndex.coerceAtLeast(0),
                                    scrollOffset = centerOffsetPx,
                                )
                            }
                        },
                        shape = CircleShape,
                        color = TextPrimary,
                        shadowElevation = 12.dp,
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
                                contentDescription = "Sync lyrics to playback",
                                tint = VoidBlack,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Sync",
                                style = MaterialTheme.typography.labelLarge,
                                color = VoidBlack,
                            )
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
        isPast -> (0.34f - distance * 0.06f).coerceAtLeast(0.16f)
        distance == 1 -> 0.50f
        distance == 2 -> 0.32f
        else -> 0.20f
    }

    val animatedAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = 340),
        label = "lyricAlpha",
    )
    val animatedScale by animateFloatAsState(
        targetValue = if (isActive) 1.03f else 0.96f,
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = 0.85f),
        label = "lyricScale",
    )
    val animatedBlur by animateDpAsState(
        targetValue = when {
            isActive -> 0.dp
            distance == 1 -> 0.5.dp
            distance == 2 -> 1.1.dp
            else -> 1.8.dp
        },
        animationSpec = tween(durationMillis = 360),
        label = "lyricBlur",
    )
    val textColor by animateColorAsState(
        targetValue = if (isActive) TextPrimary else if (isPast) TextSecondary else Color.White.copy(alpha = 0.90f),
        animationSpec = tween(durationMillis = 300),
        label = "lyricColor",
    )

    val blurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && animatedBlur > 0.dp) {
        Modifier.blur(animatedBlur)
    } else {
        Modifier
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onTap)
            .padding(horizontal = 4.dp, vertical = if (line.isInstrumental) 4.dp else 6.dp),
    ) {
        Text(
            text = line.text,
            style = MaterialTheme.typography.headlineLarge.copy(
                fontFamily = OutfitFontFamily,
                fontSize = if (line.isInstrumental) 20.sp else if (isActive) 27.sp else 23.sp,
                lineHeight = if (isActive) 34.sp else 30.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                letterSpacing = if (isActive) (-0.5).sp else (-0.25).sp,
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
                }
                .then(blurMod),
        )

        // Subtle line-window indicator (strictly line-level LRC progress, NOT fake word-level sync)
        AnimatedVisibility(visible = isActive && line.timestampMs != null) {
            Row(
                modifier = Modifier.padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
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
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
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
        style = MaterialTheme.typography.headlineMedium.copy(
            fontFamily = OutfitFontFamily,
            fontSize = 21.sp,
            lineHeight = 30.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = (-0.2).sp,
        ),
        color = TextPrimary.copy(alpha = 0.86f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
    )
}
