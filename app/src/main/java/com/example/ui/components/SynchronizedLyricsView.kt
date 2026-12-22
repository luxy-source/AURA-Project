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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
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
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Real-time synchronized lyrics view supporting both timed LRC files and static lyrics.
 * - Auto-scrolls smoothly based on ExoPlayer's playback position.
 * - Active line features spring scale, crisp bold typography, soft accent glow, and live progress sweep.
 * - Distant lines smoothly fade and softly blur on Android 12+ for liquid glass depth.
 * - Users can scroll freely (auto-scroll pauses cleanly with a floating "Sync" button).
 * - Tapping any timed lyric line immediately seeks ExoPlayer with haptic feedback.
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

    // Detect manual user scroll to temporarily yield auto-scroll
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            val now = System.currentTimeMillis()
            if (now - lastAutoScrollAt > 550L) {
                userBrowsing = true
            }
        }
    }

    // Smooth auto-scroll to keep the active lyric line in the upper-center focal zone
    val centerOffsetPx = with(density) { (-92).dp.roundToPx() }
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
        // Lyrics source badge + Import / Edit actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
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
                    .background(Color.White.copy(alpha = 0.09f))
                    .border(
                        0.7.dp,
                        if (lyricsData?.isSynchronized == true) accentSecondary.copy(alpha = 0.48f)
                        else Color.White.copy(alpha = 0.14f),
                        CircleShape,
                    )
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (lyricsData?.isSynchronized == true) Icons.Rounded.GraphicEq else Icons.Rounded.Lyrics,
                    contentDescription = null,
                    tint = if (lyricsData?.isSynchronized == true) accentSecondary else TextSecondary,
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
                    color = Color.White.copy(alpha = 0.08f),
                    border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier.testTag("lyrics_import_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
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
                    color = Color.White.copy(alpha = 0.08f),
                    border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier.testTag("lyrics_edit_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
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

        // Main lyrics scroll container with feathered top/bottom glass fade
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            if (lyricsData == null || lyricsData.lines.isEmpty()) {
                GlassEmptyState(
                    icon = Icons.Rounded.Lyrics,
                    title = "No lyrics attached",
                    subtitle = "Import a timed .lrc file or paste plain text lyrics to sing along in real time.",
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
                        top = 120.dp,
                        bottom = 180.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(if (lyricsData.isSynchronized) 20.dp else 14.dp),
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
                                activeProgress = if (index == activeIndex) activeLineProgress else 0f,
                                accentPrimary = accentPrimary,
                                accentSecondary = accentSecondary,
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

                // Floating "Sync to playback" glass pill when user manually scrolls away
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
                        color = Color(0xD9161B2A),
                        border = BorderStroke(1.dp, accentSecondary.copy(alpha = 0.6f)),
                        shadowElevation = 12.dp,
                        modifier = Modifier.testTag("lyrics_sync_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MyLocation,
                                contentDescription = "Sync lyrics to playback",
                                tint = accentSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Sync to playback",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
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
    activeProgress: Float,
    accentPrimary: Color,
    accentSecondary: Color,
    onTap: () -> Unit,
) {
    val targetAlpha = when {
        isActive -> 1f
        isPast -> (0.42f - distance * 0.08f).coerceAtLeast(0.18f)
        distance == 1 -> 0.58f
        distance == 2 -> 0.36f
        else -> 0.22f
    }

    val animatedAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = 360),
        label = "lyricAlpha",
    )
    val animatedScale by animateFloatAsState(
        targetValue = if (isActive) 1.04f else if (distance == 1) 0.96f else 0.92f,
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = 0.82f),
        label = "lyricScale",
    )
    val animatedBlur by animateDpAsState(
        targetValue = when {
            isActive -> 0.dp
            distance == 1 -> 0.4.dp
            distance == 2 -> 1.1.dp
            else -> 1.8.dp
        },
        animationSpec = tween(durationMillis = 380),
        label = "lyricBlur",
    )
    val bgGlowAlpha by animateFloatAsState(
        targetValue = if (isActive) 0.14f else 0f,
        animationSpec = tween(durationMillis = 360),
        label = "lyricGlowBg",
    )
    val textColor by animateColorAsState(
        targetValue = if (isActive) TextPrimary else if (isPast) TextSecondary else Color.White.copy(alpha = 0.88f),
        animationSpec = tween(durationMillis = 320),
        label = "lyricColor",
    )

    val blurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && animatedBlur > 0.dp) {
        Modifier.blur(animatedBlur)
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(
                        accentPrimary.copy(alpha = bgGlowAlpha),
                        accentSecondary.copy(alpha = bgGlowAlpha * 0.65f),
                        Color.Transparent,
                    ),
                ),
            )
            .clickable(onClick = onTap)
            .padding(horizontal = 10.dp, vertical = if (line.isInstrumental) 4.dp else 8.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            val baseStyle = MaterialTheme.typography.headlineLarge.copy(
                fontFamily = OutfitFontFamily,
                fontSize = if (line.isInstrumental) 20.sp else if (isActive) 25.sp else 22.sp,
                lineHeight = if (isActive) 32.sp else 28.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                letterSpacing = if (isActive) (-0.3).sp else (-0.1).sp,
            )

            // Active lyric line receives a smooth horizontal shimmer sweep matching elapsed line time
            val displayBrush = if (isActive && !line.isInstrumental) {
                val p = activeProgress.coerceIn(0.05f, 1f)
                Brush.horizontalGradient(
                    0f to Color.White,
                    p to Color.White,
                    (p + 0.16f).coerceAtMost(1f) to accentSecondary.copy(alpha = 0.78f),
                    1f to Color.White.copy(alpha = 0.60f),
                )
            } else {
                null
            }

            Text(
                text = line.text,
                style = if (displayBrush != null) baseStyle.copy(brush = displayBrush) else baseStyle,
                color = if (displayBrush != null) Color.Unspecified else textColor,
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

            AnimatedVisibility(visible = isActive && line.timestampMs != null) {
                Row(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(2.5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(activeProgress.coerceIn(0.04f, 1f))
                                .height(2.5.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.horizontalGradient(listOf(accentPrimary, accentSecondary)),
                                ),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatDuration(line.timestampMs ?: 0L),
                        style = MaterialTheme.typography.labelSmall,
                        color = accentSecondary.copy(alpha = 0.85f),
                    )
                }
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
            fontSize = 20.sp,
            lineHeight = 29.sp,
            fontWeight = FontWeight.Medium,
        ),
        color = TextPrimary.copy(alpha = 0.84f),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(0.92f)
            .padding(horizontal = 6.dp),
    )
}
