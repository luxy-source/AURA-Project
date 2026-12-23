package com.example.ui.components

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.SubcomposeAsyncImage
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.GlassElevatedSurface
import com.example.ui.theme.GlassHairline
import com.example.ui.theme.TextMuted
import java.io.File

/**
 * Pure, conservative thumbnail URL helper for Google image CDNs returned by YouTube Music.
 * Upgrades explicit low-resolution resize tokens (=wXX-hXX or =sXX) so Coil fetches the
 * highest genuine resolution the CDN serves, without touching non-Google URLs or local URIs.
 *
 * NOTE: Never fabricates or upscales local images or non-Google hosts.
 */
object ArtworkUrlHelper {
    private val googleSizeWhRegex = Regex("""=w\d+-h\d+([^/?#]*)""")
    private val googleSizeSRegex = Regex("""=s\d+([^/?#]*)""")

    private val allowedGoogleHosts = setOf(
        "lh3.googleusercontent.com",
        "lh4.googleusercontent.com",
        "lh5.googleusercontent.com",
        "lh6.googleusercontent.com",
        "yt3.googleusercontent.com",
        "yt3.ggpht.com",
    )

    fun preferHighRes(rawUrl: String?, targetPx: Int = 1080): String? {
        val clean = rawUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val parsed = runCatching { Uri.parse(clean) }.getOrNull() ?: return clean
        val host = parsed.host?.lowercase() ?: return clean
        if (host !in allowedGoogleHosts) return clean

        val safeTarget = targetPx.coerceIn(256, 1200)
        return when {
            googleSizeWhRegex.containsMatchIn(clean) -> {
                val match = googleSizeWhRegex.find(clean) ?: return clean
                val flags = match.groupValues.getOrNull(1).orEmpty()
                    .replace(Regex("""-l\d+"""), "-l90")
                    .let { if (it.isEmpty()) "-l90-rj" else it }
                clean.replaceRange(match.range, "=w$safeTarget-h$safeTarget$flags")
            }
            googleSizeSRegex.containsMatchIn(clean) -> {
                val match = googleSizeSRegex.find(clean) ?: return clean
                val flags = match.groupValues.getOrNull(1).orEmpty()
                clean.replaceRange(match.range, "=s$safeTarget$flags")
            }
            else -> clean
        }
    }
}

/**
 * Shared Coil ImageLoader configuration with generous memory + disk cache to prevent
 * repeated artwork downloads and keep large album art sharp at 60 FPS.
 */
fun buildLyvoraImageLoader(context: Context): ImageLoader {
    return ImageLoader.Builder(context)
        .memoryCache {
            MemoryCache.Builder(context)
                .maxSizePercent(0.25)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(File(context.cacheDir, "lyvora_artwork_cache"))
                .maxSizeBytes(120L * 1024L * 1024L) // 120 MB
                .build()
        }
        .crossfade(220)
        .allowHardware(true)
        .respectCacheHeaders(false)
        .build()
}

/**
 * High-quality native Compose artwork renderer with shimmer loading skeleton and clean
 * minimal placeholder when real artwork is missing or unavailable (never substitutes fake art).
 */
@Composable
fun LyvoraArtworkImage(
    url: String?,
    contentDescription: String,
    shape: Shape,
    modifier: Modifier = Modifier,
    targetSize: Dp = 240.dp,
    showBorder: Boolean = true,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val targetPx = with(density) { targetSize.roundToPx().coerceAtLeast(160) }
    val requestedUrl = remember(url, targetPx) {
        val cdnTarget = when {
            targetPx >= 600 -> 1080
            targetPx >= 320 -> 720
            else -> 544
        }
        ArtworkUrlHelper.preferHighRes(url, cdnTarget)
    }

    val borderedMod = if (showBorder) {
        modifier
            .clip(shape)
            .border(0.6.dp, GlassHairline, shape)
    } else {
        modifier.clip(shape)
    }

    if (requestedUrl.isNullOrBlank()) {
        MissingArtworkPlaceholder(modifier = borderedMod, shape = shape)
        return
    }

    val request = remember(requestedUrl, targetPx) {
        ImageRequest.Builder(context)
            .data(requestedUrl)
            .size(targetPx)
            .precision(Precision.INEXACT)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .crossfade(220)
            .build()
    }

    SubcomposeAsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        filterQuality = FilterQuality.High,
        loading = {
            SkeletonBox(
                shape = shape,
                modifier = Modifier.fillMaxSize(),
            )
        },
        error = {
            MissingArtworkPlaceholder(modifier = Modifier.fillMaxSize(), shape = shape)
        },
        modifier = borderedMod,
    )
}

@Composable
fun MissingArtworkPlaceholder(
    shape: Shape,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        GlassElevatedSurface,
                        CarbonSurface,
                    ),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Album,
            contentDescription = null,
            tint = TextMuted.copy(alpha = 0.65f),
            modifier = Modifier.size(28.dp),
        )
    }
}
