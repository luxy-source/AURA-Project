package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.EqualizerState
import com.example.data.model.LyricsData
import com.example.data.model.Playlist
import com.example.data.model.SleepTimerOption
import com.example.data.model.StreamingProviderInfo
import com.example.data.model.Track
import com.example.ui.theme.AuraTheme
import com.example.ui.theme.GlassHairline
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LyvoraTextStyles
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import java.util.Locale

@Composable
fun QueueBottomSheet(
    queue: List<Track>,
    currentIndex: Int,
    isPlaying: Boolean,
    onJumpToIndex: (Int) -> Unit,
    onMoveItem: (Int, Int) -> Unit,
    onRemoveItem: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = AuraTheme.glass.palette

    LiquidGlassBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Playback Queue",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                    )
                    Text(
                        "${queue.size} tracks queued",
                        style = LyvoraTextStyles.tabularDuration,
                        color = TextSecondary,
                    )
                }
                GlassIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close queue",
                    onClick = onDismiss,
                    tint = TextSecondary,
                    iconSize = 18.dp,
                    visualSize = 36.dp,
                )
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(thickness = 0.6.dp, color = GlassHairline)
            Spacer(Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier.heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(
                    items = queue,
                    key = { idx, t -> "${idx}_${t.id}" },
                    contentType = { _, _ -> "queue_track" },
                ) { index, track ->
                    val isCurrent = index == currentIndex
                    LiquidGlassCard(
                        onClick = { onJumpToIndex(index) },
                        elevated = isCurrent,
                        tintColor = if (isCurrent) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.03f),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TrackArtwork(
                                track = track,
                                modifier = Modifier.size(44.dp),
                                shape = RoundedCornerShape(10.dp),
                                targetSize = 96.dp,
                                showBorder = true,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    track.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isCurrent) TextPrimary else TextPrimary.copy(alpha = 0.90f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    track.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (isCurrent) {
                                Spacer(Modifier.width(6.dp))
                                AnimatedWaveformBars(isPlaying = isPlaying, color = palette.tertiary)
                            }
                            if (index > 0) {
                                IconButton(onClick = { onMoveItem(index, index - 1) }) {
                                    Icon(
                                        Icons.Rounded.ArrowUpward,
                                        contentDescription = "Move up",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            if (index < queue.lastIndex) {
                                IconButton(onClick = { onMoveItem(index, index + 1) }) {
                                    Icon(
                                        Icons.Rounded.ArrowDownward,
                                        contentDescription = "Move down",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            if (queue.size > 1) {
                                IconButton(onClick = { onRemoveItem(index) }) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Remove from queue",
                                        tint = TextMuted,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EqualizerBottomSheet(
    eqState: EqualizerState,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (String) -> Unit,
    onBandChange: (Int, Float) -> Unit,
    onBassBoostChange: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = AuraTheme.glass.palette

    LiquidGlassBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(0.6.dp, GlassHairline, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Equalizer,
                            contentDescription = null,
                            tint = TextPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            "Equalizer",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary,
                        )
                        Text(
                            if (eqState.isSupported) "Hardware audio DSP active" else "Studio EQ profile active",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
                Switch(
                    checked = eqState.isEnabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBlack,
                        checkedTrackColor = TextPrimary,
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = Color.White.copy(alpha = 0.12f),
                        uncheckedBorderColor = Color.White.copy(alpha = 0.18f),
                    ),
                )
            }

            Spacer(Modifier.height(16.dp))

            // Frequency Response Curve Card
            LiquidGlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(114.dp),
                shape = RoundedCornerShape(20.dp),
                tintColor = Color.White.copy(alpha = 0.04f),
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(114.dp)
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                ) {
                    val midY = size.height / 2f
                    // Subtle gridlines
                    drawLine(
                        color = Color.White.copy(alpha = 0.06f),
                        start = Offset(0f, size.height * 0.15f),
                        end = Offset(size.width, size.height * 0.15f),
                        strokeWidth = 0.6.dp.toPx(),
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.16f),
                        start = Offset(0f, midY),
                        end = Offset(size.width, midY),
                        strokeWidth = 0.8.dp.toPx(),
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.06f),
                        start = Offset(0f, size.height * 0.85f),
                        end = Offset(size.width, size.height * 0.85f),
                        strokeWidth = 0.6.dp.toPx(),
                    )
                    val pts = eqState.bands.mapIndexed { idx, band ->
                        val x = if (eqState.bands.size > 1) size.width * idx / (eqState.bands.size - 1) else size.width / 2f
                        val norm = (band.levelDb / eqState.maxDb.coerceAtLeast(1f)).coerceIn(-1f, 1f)
                        val y = midY - norm * (size.height * 0.42f)
                        Offset(x, y)
                    }
                    if (pts.size >= 2) {
                        val curvePath = Path().apply {
                            moveTo(pts.first().x, pts.first().y)
                            for (i in 0 until pts.lastIndex) {
                                val c1 = Offset((pts[i].x + pts[i + 1].x) / 2f, pts[i].y)
                                val c2 = Offset((pts[i].x + pts[i + 1].x) / 2f, pts[i + 1].y)
                                cubicTo(c1.x, c1.y, c2.x, c2.y, pts[i + 1].x, pts[i + 1].y)
                            }
                        }
                        val fillPath = Path().apply {
                            addPath(curvePath)
                            lineTo(pts.last().x, size.height)
                            lineTo(pts.first().x, size.height)
                            close()
                        }
                        drawPath(
                            fillPath,
                            brush = Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = if (eqState.isEnabled) 0.18f else 0.06f),
                                    Color.Transparent,
                                ),
                            ),
                        )
                        drawPath(
                            curvePath,
                            color = if (eqState.isEnabled) TextPrimary else TextMuted,
                            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                        pts.forEach { p ->
                            drawCircle(
                                color = if (eqState.isEnabled) TextPrimary else TextSecondary,
                                radius = 3.5.dp.toPx(),
                                center = p,
                            )
                            drawCircle(
                                color = if (eqState.isEnabled) palette.primary.copy(alpha = 0.35f) else Color.Transparent,
                                radius = 7.dp.toPx(),
                                center = p,
                                style = Stroke(width = 1.dp.toPx()),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Preset pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EqualizerState.presets.keys.forEach { name ->
                    LiquidGlassPill(
                        text = name,
                        selected = eqState.presetName == name,
                        onClick = { onSelectPreset(name) },
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Band sliders
            eqState.bands.forEach { band ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = band.label,
                        style = LyvoraTextStyles.tabularTimestamp,
                        color = TextSecondary,
                        modifier = Modifier.width(56.dp),
                    )
                    Slider(
                        value = band.levelDb,
                        onValueChange = { onBandChange(band.index, it) },
                        valueRange = eqState.minDb..eqState.maxDb,
                        enabled = eqState.isEnabled,
                        colors = SliderDefaults.colors(
                            thumbColor = TextPrimary,
                            activeTrackColor = TextPrimary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.14f),
                            disabledThumbColor = TextMuted,
                            disabledActiveTrackColor = Color.White.copy(alpha = 0.22f),
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = String.format(Locale.US, "%+.1f", band.levelDb),
                        style = LyvoraTextStyles.tabularTimestamp,
                        color = if (eqState.isEnabled) TextPrimary else TextMuted,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(44.dp),
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            HorizontalDivider(thickness = 0.6.dp, color = GlassHairline)
            Spacer(Modifier.height(6.dp))

            // Bass Boost
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Bass",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                    modifier = Modifier.width(56.dp),
                )
                Slider(
                    value = eqState.bassBoostPercent,
                    onValueChange = onBassBoostChange,
                    enabled = eqState.isEnabled,
                    colors = SliderDefaults.colors(
                        thumbColor = TextPrimary,
                        activeTrackColor = TextPrimary,
                        inactiveTrackColor = Color.White.copy(alpha = 0.14f),
                        disabledThumbColor = TextMuted,
                        disabledActiveTrackColor = Color.White.copy(alpha = 0.22f),
                    ),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${(eqState.bassBoostPercent * 100).toInt()}%",
                    style = LyvoraTextStyles.tabularTimestamp,
                    color = if (eqState.isEnabled) TextPrimary else TextMuted,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(44.dp),
                )
            }
        }
    }
}

@Composable
fun SleepTimerBottomSheet(
    currentOption: SleepTimerOption,
    remainingMs: Long,
    onSelectOption: (SleepTimerOption) -> Unit,
    onDismiss: () -> Unit,
) {
    LiquidGlassBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(0.6.dp, GlassHairline, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Bedtime,
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        "Sleep Timer",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                    )
                    Text(
                        text = when {
                            currentOption == SleepTimerOption.OFF -> "Playback pauses automatically with fade-out"
                            remainingMs > 0L -> "Pausing in ${formatDuration(remainingMs)}"
                            else -> "Active: ${currentOption.label}"
                        },
                        style = if (remainingMs > 0L) LyvoraTextStyles.tabularDuration else MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            LiquidGlassSurface(
                shape = RoundedCornerShape(20.dp),
                tintColor = Color.White.copy(alpha = 0.04f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SleepTimerOption.entries.forEachIndexed { index, option ->
                        val selected = currentOption == option
                        Surface(
                            onClick = {
                                onSelectOption(option)
                                onDismiss()
                            },
                            color = if (selected) Color.White.copy(alpha = 0.08f) else Color.Transparent,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    option.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (selected) TextPrimary else TextPrimary.copy(alpha = 0.85f),
                                )
                                if (selected) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = TextPrimary,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }
                        }
                        if (index < SleepTimerOption.entries.lastIndex) {
                            HorizontalDivider(
                                thickness = 0.6.dp,
                                color = GlassHairline,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LyricsEditorBottomSheet(
    track: Track,
    existingLyrics: LyricsData?,
    onSave: (String) -> Unit,
    onReset: () -> Unit,
    onImportFile: () -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(track.id, existingLyrics?.rawText) {
        mutableStateOf(
            existingLyrics?.rawText?.ifEmpty {
                "[00:00.00]♪\n[00:04.00]Enter synchronized LRC lines like this\n[00:09.00]Or paste plain text for static lyrics"
            } ?: "[00:00.00]♪\n[00:04.00]Enter synchronized LRC lines like this\n[00:09.00]Or paste plain text for static lyrics",
        )
    }

    LiquidGlassBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Edit Lyrics",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                    )
                    Text(
                        track.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                LiquidGlassButton(
                    text = "Import .LRC",
                    onClick = onImportFile,
                    primary = false,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Use [mm:ss.xx] timestamps for real-time synced scrolling, or plain lines for static lyrics.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    color = TextPrimary,
                ),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White.copy(alpha = 0.04f),
                    unfocusedContainerColor = Color.White.copy(alpha = 0.03f),
                    focusedBorderColor = Color.White.copy(alpha = 0.35f),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.12f),
                    cursorColor = TextPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .testTag("lyrics_editor_textfield"),
            )
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = {
                    onReset()
                    onDismiss()
                }) {
                    Icon(
                        Icons.Rounded.Restore,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = TextSecondary,
                    )
                    Spacer(Modifier.width(5.dp))
                    Text("Reset", color = TextSecondary)
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = TextSecondary)
                    }
                    LiquidGlassButton(
                        text = "Save Lyrics",
                        primary = true,
                        onClick = {
                            onSave(draft)
                            onDismiss()
                        },
                        modifier = Modifier.testTag("lyrics_save_button"),
                    )
                }
            }
        }
    }
}

@Composable
fun AddToPlaylistBottomSheet(
    track: Track,
    playlists: List<Playlist>,
    onAddToPlaylist: (Playlist) -> Unit,
    onCreateNew: () -> Unit,
    onDismiss: () -> Unit,
) {
    LiquidGlassBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                "Add to Playlist",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
            )
            Text(
                track.title,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(14.dp))

            LiquidGlassCard(
                onClick = {
                    onDismiss()
                    onCreateNew()
                },
                shape = RoundedCornerShape(16.dp),
                tintColor = Color.White.copy(alpha = 0.09f),
                elevated = true,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = null,
                        tint = TextPrimary,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Create new playlist",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            if (playlists.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(
                        items = playlists,
                        key = { _, p -> p.id },
                        contentType = { _, _ -> "playlist_option" },
                    ) { _, playlist ->
                        val alreadyIn = playlist.trackIds.contains(track.id)
                        LiquidGlassCard(
                            onClick = {
                                onAddToPlaylist(playlist)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(16.dp),
                            tintColor = if (alreadyIn) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.03f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        playlist.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        "${playlist.trackIds.size} tracks",
                                        style = LyvoraTextStyles.tabularDuration,
                                        color = TextSecondary,
                                    )
                                }
                                if (alreadyIn) {
                                    Spacer(Modifier.width(8.dp))
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = "Already added",
                                        tint = TextPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlaylistEditDialog(
    title: String,
    initialName: String = "",
    initialDescription: String = "",
    confirmLabel: String = "Create",
    onConfirm: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var description by remember { mutableStateOf(initialDescription) }

    LiquidGlassDialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding(),
        ) {
            Text(
                title,
                color = TextPrimary,
                style = MaterialTheme.typography.headlineMedium,
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Playlist name") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White.copy(alpha = 0.04f),
                    unfocusedContainerColor = Color.White.copy(alpha = 0.03f),
                    focusedBorderColor = Color.White.copy(alpha = 0.40f),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                    focusedLabelColor = TextPrimary,
                    unfocusedLabelColor = TextSecondary,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = TextPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("playlist_name_input"),
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description (optional)") },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White.copy(alpha = 0.04f),
                    unfocusedContainerColor = Color.White.copy(alpha = 0.03f),
                    focusedBorderColor = Color.White.copy(alpha = 0.40f),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                    focusedLabelColor = TextPrimary,
                    unfocusedLabelColor = TextSecondary,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = TextPrimary,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = TextSecondary)
                }
                Spacer(Modifier.width(8.dp))
                LiquidGlassButton(
                    text = confirmLabel,
                    primary = true,
                    enabled = name.isNotBlank(),
                    onClick = {
                        if (name.isNotBlank()) {
                            onConfirm(name, description)
                            onDismiss()
                        }
                    },
                )
            }
        }
    }
}

@Composable
fun StreamingProvidersBottomSheet(
    providers: List<StreamingProviderInfo>,
    onDismiss: () -> Unit,
) {
    LiquidGlassBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(0.6.dp, GlassHairline, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.CloudQueue,
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        "Music Source Adapters",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                    )
                    Text(
                        "Modular authorized source layer",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
            Text(
                "LYVORA supports local MediaStore and Storage Access Framework audio out of the box, and exposes clean adapter interfaces for authorized streaming services without unauthorized extraction or DRM bypass.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
            providers.forEach { provider ->
                LiquidGlassCard(
                    shape = RoundedCornerShape(18.dp),
                    tintColor = Color.White.copy(alpha = 0.04f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                provider.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.08f),
                                border = BorderStroke(0.6.dp, GlassHairline),
                            ) {
                                Text(
                                    provider.protocol,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            provider.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            provider.status,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextTertiary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AboutAuraDialog(onDismiss: () -> Unit) {
    LiquidGlassDialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(0.6.dp, GlassHairline, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Info,
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        "LYVORA",
                        color = TextPrimary,
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        "Version 1.0 · Black Liquid Glass Edition",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                    )
                }
            }
            HorizontalDivider(thickness = 0.6.dp, color = GlassHairline)
            Text(
                "Built natively with Kotlin, Jetpack Compose, Material 3, Media3 ExoPlayer, MediaSessionService, Room, and DataStore Preferences.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
            Text(
                "Features real-time synchronized LRC and static lyrics, Black Liquid Glass design, background & lock-screen playback, hardware equalizer, sleep timer, and local MediaStore/SAF library management.",
                style = MaterialTheme.typography.bodySmall,
                color = TextTertiary,
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                LiquidGlassButton(
                    text = "Done",
                    primary = true,
                    onClick = onDismiss,
                )
            }
        }
    }
}
