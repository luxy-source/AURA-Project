package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.EqualizerState
import com.example.data.model.LyricsData
import com.example.data.model.Playlist
import com.example.data.model.SleepTimerOption
import com.example.data.model.StreamingProviderInfo
import com.example.data.model.Track
import com.example.ui.theme.AuraTheme
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VoidBlack
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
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
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DeepCharcoal,
        contentColor = TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Playback Queue", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    Text("${queue.size} tracks queued", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close queue", tint = TextSecondary)
                }
            }
            Spacer(Modifier.height(12.dp))
            LazyColumn(
                modifier = Modifier.heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(queue, key = { idx, t -> "${idx}_${t.id}" }) { index, track ->
                    val isCurrent = index == currentIndex
                    LiquidGlassCard(
                        onClick = { onJumpToIndex(index) },
                        elevated = isCurrent,
                        tintColor = if (isCurrent) track.primaryColor.copy(alpha = 0.22f) else null,
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TrackArtwork(track = track, modifier = Modifier.size(44.dp), shape = RoundedCornerShape(10.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    track.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isCurrent) AuraTheme.glass.palette.tertiary else TextPrimary,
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
                                AnimatedWaveformBars(isPlaying = isPlaying, color = AuraTheme.glass.palette.tertiary)
                                Spacer(Modifier.width(6.dp))
                            }
                            if (index > 0) {
                                IconButton(onClick = { onMoveItem(index, index - 1) }) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", tint = TextSecondary, modifier = Modifier.size(18.dp))
                                }
                            }
                            if (index < queue.lastIndex) {
                                IconButton(onClick = { onMoveItem(index, index + 1) }) {
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", tint = TextSecondary, modifier = Modifier.size(18.dp))
                                }
                            }
                            if (queue.size > 1) {
                                IconButton(onClick = { onRemoveItem(index) }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Remove from queue", tint = TextTertiary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DeepCharcoal,
        contentColor = TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Equalizer, contentDescription = null, tint = palette.tertiary)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("Equalizer", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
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
                        checkedThumbColor = VoidBlack,
                        checkedTrackColor = palette.tertiary,
                    ),
                )
            }

            Spacer(Modifier.height(14.dp))

            // Live Frequency Response Curve Canvas
            LiquidGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp),
                shape = RoundedCornerShape(20.dp),
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .padding(horizontal = 18.dp, vertical = 18.dp),
                ) {
                    val midY = size.height / 2f
                    // Zero dB baseline
                    drawLine(
                        color = Color.White.copy(alpha = 0.14f),
                        start = Offset(0f, midY),
                        end = Offset(size.width, midY),
                        strokeWidth = 1.dp.toPx(),
                    )
                    val pts = eqState.bands.mapIndexed { idx, band ->
                        val x = if (eqState.bands.size > 1) size.width * idx / (eqState.bands.size - 1) else size.width / 2f
                        val norm = (band.levelDb / eqState.maxDb.coerceAtLeast(1f)).coerceIn(-1f, 1f)
                        val y = midY - norm * (size.height * 0.44f)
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
                                    palette.primary.copy(alpha = if (eqState.isEnabled) 0.40f else 0.12f),
                                    Color.Transparent,
                                ),
                            ),
                        )
                        drawPath(
                            curvePath,
                            brush = Brush.horizontalGradient(listOf(palette.primary, palette.secondary, palette.tertiary)),
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                        pts.forEach { p ->
                            drawCircle(color = Color.White, radius = 4.dp.toPx(), center = p)
                            drawCircle(color = palette.primary, radius = 7.dp.toPx(), center = p, style = Stroke(width = 1.5.dp.toPx()))
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Preset chips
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
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        modifier = Modifier.width(56.dp),
                    )
                    Slider(
                        value = band.levelDb,
                        onValueChange = { onBandChange(band.index, it) },
                        valueRange = eqState.minDb..eqState.maxDb,
                        enabled = eqState.isEnabled,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = palette.primary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.14f),
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = String.format(Locale.US, "%+.1f", band.levelDb),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        modifier = Modifier.width(44.dp),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Bass Boost
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Bass",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.tertiary,
                    modifier = Modifier.width(56.dp),
                )
                Slider(
                    value = eqState.bassBoostPercent,
                    onValueChange = onBassBoostChange,
                    enabled = eqState.isEnabled,
                    colors = SliderDefaults.colors(
                        thumbColor = palette.tertiary,
                        activeTrackColor = palette.tertiary,
                        inactiveTrackColor = Color.White.copy(alpha = 0.14f),
                    ),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${(eqState.bassBoostPercent * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    modifier = Modifier.width(44.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerBottomSheet(
    currentOption: SleepTimerOption,
    remainingMs: Long,
    onSelectOption: (SleepTimerOption) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = DeepCharcoal,
        contentColor = TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = AuraTheme.glass.palette.tertiary)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("Sleep Timer", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    Text(
                        if (currentOption == SleepTimerOption.OFF) "Playback pauses automatically with fade-out"
                        else if (remainingMs > 0L) "Pausing in ${formatDuration(remainingMs)}"
                        else "Active: ${currentOption.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            SleepTimerOption.entries.forEach { option ->
                val selected = currentOption == option
                LiquidGlassCard(
                    onClick = {
                        onSelectOption(option)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(16.dp),
                    tintColor = if (selected) AuraTheme.glass.palette.primary.copy(alpha = 0.25f) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(option.label, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        if (selected) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = AuraTheme.glass.palette.tertiary, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DeepCharcoal,
        contentColor = TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Edit Lyrics", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    Text(track.title, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1)
                }
                TextButton(onClick = onImportFile) {
                    Text("Import .LRC", color = AuraTheme.glass.palette.tertiary)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Use [mm:ss.xx] timestamps for real-time synced scrolling, or plain lines for static lyrics.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily, color = TextPrimary),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AuraTheme.glass.palette.tertiary,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                    cursorColor = AuraTheme.glass.palette.tertiary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .testTag("lyrics_editor_textfield"),
            )
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = {
                    onReset()
                    onDismiss()
                }) {
                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp), tint = TextSecondary)
                    Spacer(Modifier.width(4.dp))
                    Text("Reset", color = TextSecondary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = TextSecondary)
                    }
                    Button(
                        onClick = {
                            onSave(draft)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AuraTheme.glass.palette.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.testTag("lyrics_save_button"),
                    ) {
                        Text("Save Lyrics")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistBottomSheet(
    track: Track,
    playlists: List<Playlist>,
    onAddToPlaylist: (Playlist) -> Unit,
    onCreateNew: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = DeepCharcoal,
        contentColor = TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Text("Add to Playlist", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
            Text(track.title, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Spacer(Modifier.height(14.dp))

            LiquidGlassCard(
                onClick = {
                    onDismiss()
                    onCreateNew()
                },
                shape = RoundedCornerShape(16.dp),
                tintColor = AuraTheme.glass.palette.primary.copy(alpha = 0.22f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, tint = AuraTheme.glass.palette.tertiary)
                    Spacer(Modifier.width(12.dp))
                    Text("Create new playlist", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                }
            }

            Spacer(Modifier.height(10.dp))

            playlists.forEach { playlist ->
                val alreadyIn = playlist.trackIds.contains(track.id)
                LiquidGlassCard(
                    onClick = {
                        onAddToPlaylist(playlist)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(playlist.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text("${playlist.trackIds.size} tracks", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        if (alreadyIn) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Already added", tint = AuraTheme.glass.palette.tertiary, modifier = Modifier.size(18.dp))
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

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeepCharcoal,
        title = { Text(title, color = TextPrimary, style = MaterialTheme.typography.headlineMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Playlist name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AuraTheme.glass.palette.tertiary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("playlist_name_input"),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AuraTheme.glass.palette.tertiary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onConfirm(name, description)
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = AuraTheme.glass.palette.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StreamingProvidersBottomSheet(
    providers: List<StreamingProviderInfo>,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = DeepCharcoal,
        contentColor = TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CloudQueue, contentDescription = null, tint = AuraTheme.glass.palette.tertiary)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("Music Source Adapters", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    Text("Modular authorized source layer", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
            Text(
                "LYVORA supports local MediaStore and Storage Access Framework audio out of the box, and exposes clean adapter interfaces for authorized streaming services without unauthorized extraction or DRM bypass.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
            providers.forEach { provider ->
                LiquidGlassCard(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(provider.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.08f),
                                border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.14f)),
                            ) {
                                Text(
                                    provider.protocol,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AuraTheme.glass.palette.tertiary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(provider.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Spacer(Modifier.height(4.dp))
                        Text(provider.status, style = MaterialTheme.typography.labelSmall, color = TextTertiary)
                    }
                }
            }
        }
    }
}

@Composable
fun AboutAuraDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeepCharcoal,
        icon = { Icon(Icons.Rounded.Info, contentDescription = null, tint = AuraTheme.glass.palette.primary) },
        title = { Text("LYVORA", color = TextPrimary, style = MaterialTheme.typography.headlineMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Version 1.0 · Dark Premium Edition",
                    style = MaterialTheme.typography.labelMedium,
                    color = AuraTheme.glass.palette.primary,
                )
                Text(
                    "Built natively with Kotlin, Jetpack Compose, Material 3, Media3 ExoPlayer, MediaSessionService, Room, and DataStore Preferences.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                Text(
                    "Features real-time synchronized LRC and static lyrics, restrained dark editorial design, background & lock-screen playback, hardware equalizer, sleep timer, and local MediaStore/SAF library management.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextTertiary,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = TextPrimary, contentColor = VoidBlack),
                shape = CircleShape,
            ) {
                Text("Done")
            }
        },
    )
}
