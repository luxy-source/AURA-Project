package com.example.ui.screens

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.UserSettings
import com.example.data.model.AudioQuality
import com.example.data.model.SleepTimerOption
import com.example.data.model.ThemePreset
import com.example.data.remote.YouTubeAccountUiState
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.formatBytes
import com.example.ui.components.formatDuration
import com.example.ui.theme.AuraTheme
import com.example.ui.theme.AuroraGlowPalette
import com.example.ui.theme.LiquidVioletPalette
import com.example.ui.theme.OceanCyanPalette
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VelvetRosePalette
import com.example.ui.theme.VoidBlack

@Composable
fun SettingsScreen(
    settings: UserSettings,
    cacheSizeBytes: Long,
    localTrackCount: Int,
    sleepTimerOption: SleepTimerOption,
    sleepTimerRemainingMs: Long,
    bottomContentPadding: PaddingValues,
    onSelectTheme: (ThemePreset) -> Unit,
    onGlassIntensityChange: (Float) -> Unit,
    onSelectAudioQuality: (AudioQuality) -> Unit,
    onToggleGapless: (Boolean) -> Unit,
    onToggleSkipSilence: (Boolean) -> Unit,
    onToggleAutoplay: (Boolean) -> Unit,
    onToggleLyricsAutoScroll: (Boolean) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onScanDevice: () -> Unit,
    onImportAudio: () -> Unit,
    onClearCache: () -> Unit,
    onOpenStreamingProviders: () -> Unit,
    youtubeAccount: YouTubeAccountUiState = YouTubeAccountUiState(),
    onOpenYouTubeSignIn: () -> Unit = {},
    onSignOutYouTube: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
    diagnosticsSummary: String = "Inspect cipher, config, auth & client logs",
    onOpenAbout: () -> Unit,
) {
    val palette = AuraTheme.glass.palette

    LazyColumn(
        contentPadding = PaddingValues(
            top = 12.dp,
            start = 20.dp,
            end = 20.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("settings_screen"),
    ) {
        item {
            Text("Settings", style = MaterialTheme.typography.displayMedium, color = TextPrimary)
            Spacer(Modifier.height(4.dp))
            Text("Customize Liquid Glass optics, audio engine, and storage.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }

        // Theme & Glass Optics
        item {
            SettingsSectionLabel(icon = Icons.Rounded.Palette, title = "Liquid Glass Theme")
            Spacer(Modifier.height(10.dp))
            LiquidGlassCard(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ThemePreset.entries.forEach { preset ->
                        val preview = when (preset) {
                            ThemePreset.LIQUID_VIOLET -> LiquidVioletPalette
                            ThemePreset.OCEAN_CYAN -> OceanCyanPalette
                            ThemePreset.AURORA_GLOW -> AuroraGlowPalette
                            ThemePreset.VELVET_ROSE -> VelvetRosePalette
                        }
                        val selected = settings.themePreset == preset
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (selected) preview.primary.copy(alpha = 0.20f) else Color.Transparent)
                                .clickable { onSelectTheme(preset) }
                                .padding(horizontal = 10.dp, vertical = 10.dp)
                                .testTag("theme_${preset.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(preview.primary, preview.tertiary)))
                                    .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(preset.label, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Text(preset.subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                            if (selected) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = preview.tertiary, modifier = Modifier.size(20.dp))
                            }
                        }
                    }

                    Spacer(Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Glass Frosted Intensity", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                        Text("${(settings.glassIntensity * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = palette.tertiary)
                    }
                    Slider(
                        value = settings.glassIntensity,
                        onValueChange = onGlassIntensityChange,
                        valueRange = 0.5f..1.4f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = palette.tertiary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.14f),
                        ),
                    )
                }
            }
        }

        // Audio Quality
        item {
            SettingsSectionLabel(icon = Icons.Rounded.HighQuality, title = "Audio Quality")
            Spacer(Modifier.height(10.dp))
            LiquidGlassCard(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AudioQuality.entries.forEach { quality ->
                        val selected = settings.audioQuality == quality
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) palette.primary.copy(alpha = 0.22f) else Color.Transparent)
                                .clickable { onSelectAudioQuality(quality) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(quality.label, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Text(quality.subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                            if (selected) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = palette.tertiary, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }

        // Sound & Playback Engine
        item {
            SettingsSectionLabel(icon = Icons.Rounded.Equalizer, title = "Playback & Audio Engine")
            Spacer(Modifier.height(10.dp))
            LiquidGlassCard(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    SettingsActionRow(
                        icon = Icons.Rounded.Equalizer,
                        title = "Equalizer & Bass Boost",
                        subtitle = "Active preset: ${settings.eqPresetName}",
                        onClick = onOpenEqualizer,
                        testTag = "settings_eq_row",
                    )
                    SettingsActionRow(
                        icon = Icons.Rounded.Bedtime,
                        title = "Sleep Timer",
                        subtitle = if (sleepTimerOption == SleepTimerOption.OFF) "Off"
                        else if (sleepTimerRemainingMs > 0L) "${formatDuration(sleepTimerRemainingMs)} remaining"
                        else sleepTimerOption.label,
                        onClick = onOpenSleepTimer,
                        testTag = "settings_sleep_row",
                    )
                    SettingsToggleRow(
                        title = "Gapless Playback",
                        subtitle = "Seamless queue transitions via Media3",
                        checked = settings.gaplessEnabled,
                        onCheckedChange = onToggleGapless,
                    )
                    SettingsToggleRow(
                        title = "Skip Silence",
                        subtitle = "Automatically trim silent gaps in audio",
                        checked = settings.skipSilenceEnabled,
                        onCheckedChange = onToggleSkipSilence,
                    )
                    SettingsToggleRow(
                        title = "Autoplay Similar",
                        subtitle = "Continue smoothly when queue completes",
                        checked = settings.autoplayEnabled,
                        onCheckedChange = onToggleAutoplay,
                    )
                    SettingsToggleRow(
                        title = "Auto-Scroll Synchronized Lyrics",
                        subtitle = "Follow ExoPlayer position smoothly",
                        checked = settings.lyricsAutoScroll,
                        onCheckedChange = onToggleLyricsAutoScroll,
                        leadingIcon = Icons.Rounded.Lyrics,
                    )
                }
            }
        }

        // Storage & Sources
        item {
            SettingsSectionLabel(icon = Icons.Rounded.Storage, title = "Storage & Music Sources")
            Spacer(Modifier.height(10.dp))
            LiquidGlassCard(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    SettingsActionRow(
                        icon = Icons.Rounded.Refresh,
                        title = "Scan Local MediaStore",
                        subtitle = "$localTrackCount device/imported tracks loaded",
                        onClick = onScanDevice,
                    )
                    SettingsActionRow(
                        icon = Icons.Rounded.FolderOpen,
                        title = "Import Audio Files (SAF)",
                        subtitle = "Add MP3, FLAC, WAV, or M4A securely",
                        onClick = onImportAudio,
                    )
                    SettingsActionRow(
                        icon = Icons.Rounded.DeleteSweep,
                        title = "Clear Stream & Temp Cache",
                        subtitle = "Currently using ${formatBytes(cacheSizeBytes)}",
                        onClick = onClearCache,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_youtube_account_row")
                            .clickable(onClick = onOpenYouTubeSignIn)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountCircle,
                            contentDescription = null,
                            tint = if (youtubeAccount.isSignedIn) palette.tertiary else TextSecondary,
                            modifier = Modifier.size(21.dp),
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("YouTube Music Account", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text(
                                text = if (youtubeAccount.isSignedIn) {
                                    buildString {
                                        append(youtubeAccount.displayName ?: "Signed in")
                                        youtubeAccount.channelHandle?.let { append(" · $it") }
                                        append(" · Authenticated")
                                    }
                                } else {
                                    "Not signed in (Anonymous) · Tap to sign in"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                        if (youtubeAccount.isSignedIn) {
                            TextButton(
                                onClick = onSignOutYouTube,
                                modifier = Modifier.testTag("settings_youtube_signout_button"),
                            ) {
                                Text("Sign Out", color = palette.tertiary, style = MaterialTheme.typography.labelMedium)
                            }
                        } else {
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = TextTertiary)
                        }
                    }
                    SettingsActionRow(
                        icon = Icons.Rounded.CloudQueue,
                        title = "Authorized Streaming Adapters",
                        subtitle = "Modular provider architecture",
                        onClick = onOpenStreamingProviders,
                    )
                    SettingsActionRow(
                        icon = Icons.Rounded.BugReport,
                        title = "Playback Diagnostics & Logs",
                        subtitle = diagnosticsSummary,
                        onClick = onOpenDiagnostics,
                        testTag = "settings_diagnostics_row",
                    )
                }
            }
        }

        // About
        item {
            LiquidGlassCard(
                onClick = onOpenAbout,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth().testTag("settings_about_row"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = palette.tertiary, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("About Aura", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text("Version 1.0 · Liquid Glass Music Player", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = TextTertiary)
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionLabel(icon: ImageVector, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp)) {
        Icon(icon, contentDescription = null, tint = AuraTheme.glass.palette.tertiary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = TextTertiary)
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    leadingIcon: ImageVector? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            Icon(leadingIcon, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(21.dp))
            Spacer(Modifier.width(14.dp))
        }
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = VoidBlack,
                checkedTrackColor = AuraTheme.glass.palette.tertiary,
            ),
        )
    }
}
