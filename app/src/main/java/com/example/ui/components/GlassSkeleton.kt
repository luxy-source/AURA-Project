package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.GlassHairline
import com.example.ui.theme.LyvoraShapes
import com.example.ui.theme.LyvoraSpacing

/**
 * Low-contrast dark glass shimmer brush tuned for #050505 OLED backgrounds.
 */
@Composable
fun rememberGlassShimmerBrush(): Brush {
    val transition = rememberInfiniteTransition(label = "glassShimmer")
    val translate by transition.animateFloat(
        initialValue = -320f,
        targetValue = 1100f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerOffset",
    )
    return Brush.linearGradient(
        colors = listOf(
            Color(0xFF141416),
            Color(0xFF232327),
            Color(0xFF141416),
        ),
        start = Offset(translate, 0f),
        end = Offset(translate + 320f, 180f),
    )
}

@Composable
fun SkeletonBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(10.dp),
) {
    val brush = rememberGlassShimmerBrush()
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush),
    )
}

@Composable
fun GlassSkeleton(
    width: Dp = Dp.Unspecified,
    height: Dp = 14.dp,
    shape: Shape = CircleShape,
    modifier: Modifier = Modifier,
) {
    val sizedMod = if (width != Dp.Unspecified) modifier.width(width).height(height) else modifier.height(height)
    SkeletonBox(modifier = sizedMod, shape = shape)
}

@Composable
fun SkeletonTrackRow(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SkeletonBox(
            shape = LyvoraShapes.artworkSmall,
            modifier = Modifier.size(48.dp),
        )
        Spacer(Modifier.width(LyvoraSpacing.md))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            SkeletonBox(
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth(0.68f)
                    .height(13.dp),
            )
            SkeletonBox(
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth(0.42f)
                    .height(10.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        SkeletonBox(
            shape = CircleShape,
            modifier = Modifier
                .width(34.dp)
                .height(10.dp),
        )
    }
}

@Composable
fun SkeletonArtworkCard(
    modifier: Modifier = Modifier,
    cardSize: Dp = 156.dp,
    isCircle: Boolean = false,
) {
    Column(modifier = modifier.width(cardSize)) {
        SkeletonBox(
            shape = if (isCircle) CircleShape else LyvoraShapes.artworkCard,
            modifier = Modifier
                .size(cardSize)
                .border(0.6.dp, GlassHairline, if (isCircle) CircleShape else LyvoraShapes.artworkCard),
        )
        Spacer(Modifier.height(10.dp))
        SkeletonBox(
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth(0.76f)
                .height(13.dp),
        )
        Spacer(Modifier.height(6.dp))
        SkeletonBox(
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth(0.50f)
                .height(10.dp),
        )
    }
}

@Composable
fun SkeletonHomeSection(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = LyvoraSpacing.screenHorizontal),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SkeletonBox(
                shape = CircleShape,
                modifier = Modifier
                    .width(148.dp)
                    .height(20.dp),
            )
            SkeletonBox(
                shape = CircleShape,
                modifier = Modifier
                    .width(52.dp)
                    .height(12.dp),
            )
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = LyvoraSpacing.screenHorizontal),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            userScrollEnabled = false,
        ) {
            items(3) {
                SkeletonArtworkCard(cardSize = 156.dp)
            }
        }
    }
}

@Composable
fun SkeletonPlaylistCard(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(LyvoraShapes.card)
            .background(Color(0xFF101012))
            .border(0.6.dp, GlassHairline, LyvoraShapes.card)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SkeletonBox(
            shape = LyvoraShapes.artworkMedium,
            modifier = Modifier.size(56.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SkeletonBox(shape = CircleShape, modifier = Modifier.fillMaxWidth(0.58f).height(14.dp))
            SkeletonBox(shape = CircleShape, modifier = Modifier.fillMaxWidth(0.38f).height(10.dp))
        }
    }
}

@Composable
fun SkeletonPlayerMeta(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SkeletonBox(shape = CircleShape, modifier = Modifier.fillMaxWidth(0.65f).height(22.dp))
        SkeletonBox(shape = CircleShape, modifier = Modifier.fillMaxWidth(0.40f).height(14.dp))
    }
}

@Composable
fun SkeletonLyricsLines(modifier: Modifier = Modifier) {
    val widths = listOf(0.78f, 0.90f, 0.62f, 0.85f, 0.72f, 0.56f, 0.82f)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(26.dp),
    ) {
        widths.forEachIndexed { idx, w ->
            SkeletonBox(
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth(w)
                    .height(if (idx == 2) 26.dp else 20.dp),
            )
        }
    }
}
