package com.example.ui.components

import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.Track
import com.example.ui.theme.AuraTheme
import com.example.ui.theme.DeepObsidian
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import java.util.Locale

fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}

fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.1f MB", mb)
}

/**
 * Restrained LYVORA atmospheric backdrop — deep OLED black with ultra-soft, low-saturation
 * diffused artwork tint. Uses hardware RenderEffect blur on Android 12+.
 */
@Composable
fun AmbientGlowBackground(
    accentPrimary: Color = AuraTheme.glass.palette.glowPrimary,
    accentSecondary: Color = AuraTheme.glass.palette.glowSecondary,
    intensity: Float = 0.28f,
    animated: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val primaryColor by animateColorAsState(
        targetValue = accentPrimary,
        animationSpec = tween(durationMillis = 1000),
        label = "ambientPrimary",
    )
    val secondaryColor by animateColorAsState(
        targetValue = accentSecondary,
        animationSpec = tween(durationMillis = 1000),
        label = "ambientSecondary",
    )

    val drift = if (animated) {
        val transition = rememberInfiniteTransition(label = "ambientDrift")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(18_000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "driftFactor",
        ).value
    } else {
        0.5f
    }

    val clamped = intensity.coerceIn(0f, 0.55f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(VoidBlack),
    ) {
        val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Modifier.blur(110.dp)
        } else {
            Modifier
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(blurModifier),
        ) {
            val w = size.width
            val h = size.height

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = clamped * 0.68f),
                        primaryColor.copy(alpha = clamped * 0.14f),
                        Color.Transparent,
                    ),
                    center = Offset(w * (0.28f + drift * 0.14f), h * (0.16f + drift * 0.05f)),
                    radius = w * 0.95f,
                ),
                radius = w * 0.95f,
                center = Offset(w * (0.28f + drift * 0.14f), h * (0.16f + drift * 0.05f)),
            )

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        secondaryColor.copy(alpha = clamped * 0.45f),
                        secondaryColor.copy(alpha = clamped * 0.08f),
                        Color.Transparent,
                    ),
                    center = Offset(w * (0.82f - drift * 0.16f), h * (0.42f + drift * 0.08f)),
                    radius = w * 0.85f,
                ),
                radius = w * 0.85f,
                center = Offset(w * (0.82f - drift * 0.16f), h * (0.42f + drift * 0.08f)),
            )
        }

        // Deep charcoal vignette preserving crisp readability and luxury restraint
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            DeepObsidian.copy(alpha = 0.18f),
                            VoidBlack.copy(alpha = 0.56f),
                            VoidBlack.copy(alpha = 0.92f),
                        ),
                    ),
                ),
        )

        content()
    }
}

/**
 * Refined matte-frosted dark charcoal container with subtle hairline border.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    elevated: Boolean = false,
    onClick: (() -> Unit)? = null,
    tintColor: Color? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val glass = AuraTheme.glass
    val fill = tintColor ?: if (elevated) glass.surfaceFillElevated else glass.surfaceFill
    val borderBrush = Brush.verticalGradient(
        colors = listOf(
            glass.borderHighlight,
            glass.borderSubtle,
        ),
    )

    val interactiveMod = if (onClick != null) {
        Modifier.clickable(onClick = onClick)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(fill)
            .border(
                border = BorderStroke(0.6.dp, borderBrush),
                shape = shape,
            )
            .then(interactiveMod),
        content = content,
    )
}

@Composable
fun LiquidGlassPill(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    leadingIcon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
) {
    val glass = AuraTheme.glass
    val bgColor = if (selected) {
        TextPrimary
    } else {
        glass.surfaceFillElevated
    }
    val contentColor = if (selected) VoidBlack else TextSecondary
    val borderColor = if (selected) Color.Transparent else glass.borderHighlight

    val clickMod = if (onClick != null) {
        Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(onClick = onClick)
    } else {
        Modifier.clip(CircleShape)
    }

    Row(
        modifier = modifier
            .then(clickMod)
            .background(bgColor, CircleShape)
            .border(0.6.dp, borderColor, CircleShape)
            .padding(horizontal = 15.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
            maxLines = 1,
        )
    }
}

/**
 * Ensures 48dp minimum touch target around understated circular icon controls.
 */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = TextPrimary,
    containerColor: Color = Color.White.copy(alpha = 0.08f),
    iconSize: Dp = 20.dp,
    visualSize: Dp = 38.dp,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .size(visualSize)
                .clip(CircleShape)
                .background(containerColor)
                .border(0.6.dp, Color.White.copy(alpha = 0.10f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@Composable
fun TrackArtwork(
    track: Track?,
    modifier: Modifier = Modifier,
    @DrawableRes fallbackRes: Int = R.drawable.img_cover_midnight_1797876702280,
    shape: Shape = RoundedCornerShape(12.dp),
    contentDescription: String? = null,
) {
    val context = LocalContext.current
    val resolvedRes = track?.artworkRes ?: fallbackRes
    val uri = track?.artworkUri

    if (!uri.isNullOrBlank()) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(uri)
                .crossfade(true)
                .error(resolvedRes)
                .placeholder(resolvedRes)
                .build(),
            contentDescription = contentDescription ?: track.title,
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(shape),
        )
    } else {
        Image(
            painter = painterResource(id = resolvedRes),
            contentDescription = contentDescription ?: track?.title ?: "Artwork",
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(shape),
        )
    }
}

@Composable
fun AnimatedWaveformBars(
    isPlaying: Boolean,
    color: Color = AuraTheme.glass.palette.primary,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "waveform")
    val bar1 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "b1",
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 0.30f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
        label = "b2",
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(360), RepeatMode.Reverse),
        label = "b3",
    )
    val heights = if (isPlaying) listOf(bar1, bar2, bar3) else listOf(0.30f, 0.52f, 0.30f)

    Row(
        modifier = modifier.height(14.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        heights.forEach { fraction ->
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height((13f * fraction).dp)
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}

@Composable
fun GlassEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.06f))
                .border(0.6.dp, Color.White.copy(alpha = 0.12f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(20.dp))
            Surface(
                onClick = onAction,
                shape = CircleShape,
                color = TextPrimary,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = VoidBlack,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
                )
            }
        }
    }
}
