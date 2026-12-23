package com.example.ui.components

import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.model.Track
import com.example.ui.theme.AuraTheme
import com.example.ui.theme.GlassFillDialog
import com.example.ui.theme.GlassFillSheet
import com.example.ui.theme.GlassHairline
import com.example.ui.theme.GraphiteDeep
import com.example.ui.theme.LyvoraShapes
import com.example.ui.theme.ObsidianBlack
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
 * Restrained LYVORA atmospheric backdrop — #050505 obsidian base with subtle diffused
 * low-saturation artwork tint. Never applies blur to foreground content.
 */
@Composable
fun AmbientGlowBackground(
    accentPrimary: Color = AuraTheme.glass.palette.glowPrimary,
    accentSecondary: Color = AuraTheme.glass.palette.glowSecondary,
    intensity: Float = 0.22f,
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
                animation = tween(20_000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "driftFactor",
        ).value
    } else {
        0.5f
    }

    val clamped = intensity.coerceIn(0f, 0.45f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack),
    ) {
        val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Modifier.blur(120.dp)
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
                        primaryColor.copy(alpha = clamped * 0.56f),
                        primaryColor.copy(alpha = clamped * 0.12f),
                        Color.Transparent,
                    ),
                    center = Offset(w * (0.28f + drift * 0.14f), h * (0.14f + drift * 0.05f)),
                    radius = w * 0.92f,
                ),
                radius = w * 0.92f,
                center = Offset(w * (0.28f + drift * 0.14f), h * (0.14f + drift * 0.05f)),
            )

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        secondaryColor.copy(alpha = clamped * 0.36f),
                        secondaryColor.copy(alpha = clamped * 0.07f),
                        Color.Transparent,
                    ),
                    center = Offset(w * (0.82f - drift * 0.16f), h * (0.40f + drift * 0.08f)),
                    radius = w * 0.85f,
                ),
                radius = w * 0.85f,
                center = Offset(w * (0.82f - drift * 0.16f), h * (0.40f + drift * 0.08f)),
            )
        }

        // Deep #050505 vignette preserving crisp white text contrast
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            GraphiteDeep.copy(alpha = 0.22f),
                            ObsidianBlack.copy(alpha = 0.68f),
                            ObsidianBlack.copy(alpha = 0.96f),
                        ),
                    ),
                ),
        )

        content()
    }
}

/**
 * Core Black Liquid Glass container using layered translucent dark scrim + top inner
 * specular sheen + top-to-bottom hairline border. Sharp at 60 FPS across API 24-37.
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = LyvoraShapes.card,
    elevated: Boolean = false,
    tintColor: Color? = null,
    borderStrength: Float = 1f,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val glass = AuraTheme.glass
    val fill = tintColor ?: if (elevated) glass.surfaceFillElevated else glass.surfaceFill
    val borderBrush = Brush.verticalGradient(
        colors = listOf(
            glass.borderHighlight.copy(alpha = (glass.borderHighlight.alpha * borderStrength).coerceIn(0f, 0.32f)),
            glass.borderSubtle.copy(alpha = (glass.borderSubtle.alpha * borderStrength).coerceIn(0f, 0.16f)),
        ),
    )
    val specularBrush = Brush.verticalGradient(
        colors = listOf(
            glass.topSpecular.copy(alpha = glass.topSpecular.alpha * if (elevated) 1.25f else 0.9f),
            Color.Transparent,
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
            .background(specularBrush)
            .border(
                border = BorderStroke(0.6.dp, borderBrush),
                shape = shape,
            )
            .then(interactiveMod),
        content = content,
    )
}

@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = LyvoraShapes.card,
    elevated: Boolean = false,
    onClick: (() -> Unit)? = null,
    tintColor: Color? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    LiquidGlassSurface(
        modifier = modifier,
        shape = shape,
        elevated = elevated,
        tintColor = tintColor,
        onClick = onClick,
        content = content,
    )
}

/**
 * Refined pill action button with crisp spring press micro-interaction and 48dp touch target.
 */
@Composable
fun LiquidGlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "glassBtnScale",
    )
    val glass = AuraTheme.glass
    val bgColor = when {
        !enabled -> Color.White.copy(alpha = 0.06f)
        primary -> TextPrimary
        else -> glass.surfaceFillElevated
    }
    val contentColor = when {
        !enabled -> TextSecondary.copy(alpha = 0.45f)
        primary -> ObsidianBlack
        else -> TextPrimary
    }
    val borderColor = if (primary) Color.Transparent else glass.borderHighlight

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .scale(scale)
            .clip(CircleShape)
            .background(bgColor, CircleShape)
            .border(0.6.dp, borderColor, CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(color = if (primary) ObsidianBlack else Color.White),
                onClick = onClick,
            )
            .padding(horizontal = 20.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(7.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
                maxLines = 1,
            )
        }
    }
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
    val bgColor by animateColorAsState(
        targetValue = if (selected) TextPrimary else glass.surfaceFillElevated,
        animationSpec = tween(180),
        label = "pillBg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) VoidBlack else TextSecondary,
        animationSpec = tween(180),
        label = "pillFg",
    )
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
 * Ensures 48dp minimum touch target around understated circular glass icon controls.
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
                .border(0.6.dp, Color.White.copy(alpha = 0.11f), CircleShape),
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

/**
 * Unified Black Liquid Glass modal bottom sheet with hairline top rim & grabber bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiquidGlassBottomSheet(
    onDismissRequest: () -> Unit,
    skipPartiallyExpanded: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = skipPartiallyExpanded)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = LyvoraShapes.sheet,
        containerColor = GlassFillSheet,
        contentColor = TextPrimary,
        scrimColor = Color.Black.copy(alpha = 0.65f),
        dragHandle = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.6.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color.Transparent, Color.White.copy(alpha = 0.22f), Color.Transparent),
                            ),
                        ),
                )
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.26f)),
                )
                Spacer(Modifier.height(8.dp))
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            content = content,
        )
    }
}

/**
 * Unified Black Liquid Glass dialog container with specular upper rim and subtle depth.
 */
@Composable
fun LiquidGlassDialog(
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            LiquidGlassSurface(
                shape = LyvoraShapes.dialog,
                elevated = true,
                tintColor = GlassFillDialog,
                borderStrength = 1.25f,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    content = content,
                )
            }
        }
    }
}

/**
 * Collapsing sticky header that starts transparent at scroll offset 0 and smoothly transitions
 * opacity, dark translucent scrim, bottom hairline, and centered title alpha as the user scrolls.
 */
@Composable
fun CollapsingGlassHeader(
    title: String,
    collapseProgress: Float,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val clamped = collapseProgress.coerceIn(0f, 1f)
    val bgAlpha = clamped * 0.88f
    val borderAlpha = clamped * 0.10f
    val titleAlpha = ((clamped - 0.25f) / 0.75f).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(ObsidianBlack.copy(alpha = bgAlpha))
            .statusBarsPadding(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 12.dp),
        ) {
            if (leading != null) {
                Box(modifier = Modifier.align(Alignment.CenterStart)) {
                    leading()
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 56.dp)
                    .alpha(titleAlpha),
            )
            if (trailing != null) {
                Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                    trailing()
                }
            }
        }
        HorizontalDivider(
            thickness = 0.6.dp,
            color = Color.White.copy(alpha = borderAlpha),
        )
    }
}

@Composable
fun TrackArtwork(
    track: Track?,
    modifier: Modifier = Modifier,
    @DrawableRes fallbackRes: Int = R.drawable.img_cover_midnight_1797876702280,
    shape: Shape = LyvoraShapes.artworkMedium,
    contentDescription: String? = null,
    targetSize: Dp = 180.dp,
    showBorder: Boolean = false,
) {
    LyvoraArtworkImage(
        url = track?.artworkUri,
        contentDescription = contentDescription ?: track?.title ?: "Album artwork",
        shape = shape,
        targetSize = targetSize,
        showBorder = showBorder,
        modifier = modifier,
    )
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
                .background(Color.White.copy(alpha = 0.05f))
                .border(0.6.dp, GlassHairline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(26.dp),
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
            LiquidGlassButton(
                text = actionLabel,
                onClick = onAction,
                primary = true,
            )
        }
    }
}
