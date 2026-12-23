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
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.example.ui.components.CollapsingGlassHeader
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.formatBytes
import com.example.ui.components.formatDuration
import com.example.ui.theme.AuraTheme
import com.example.ui.theme.AuroraGlowPalette
import com.example.ui.theme.GlassHairline
import com.example.ui.theme.LiquidVioletPalette
import com.example.ui.theme.LyvoraShapes
import com.example.ui.theme.LyvoraSpacing
import com.example.ui.theme.LyvoraTextStyles
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OceanCyanPalette
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VelvetRosePalette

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
    val listState = rememberLazyListState()
    val headerCollapse by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / 150f).coerceIn(0f, 1f)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                top = 66.dp,
                start = LyvoraSpacing.screenHorizontal,
                end = LyvoraSpacing.screenHorizontal,
                bottom = bottomContentPadding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .testTag("settings_screen"),
        ) {
            item(key = "set_hdr") {
                Column {
                    Text("Settings", style = MaterialTheme.typography.displayLarge, color = TextPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Appearance, audio engine, and connected sources.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                }
            }

            // Appearance
            item(key = "set_appearance") {
                SettingsSectionLabel(icon = Icons.Rounded.Palette, title = "Appearance")
                Spacer(Modifier.height(10.dp))
                LiquidGlassCard(shape = LyvoraShapes.card, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) Color.White.copy(alpha = 0.08f) else Color.Transparent)
                                    .clickable { onSelectTheme(preset) }
                                    .padding(horizontal = 10.dp, vertical = 10.dp)
                                    .testTag("theme_${preset.name.lowercase()}"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(listOf(preview.primary, preview.secondary)))
                                        .border(0.8.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(preset.label, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                    Text(preset.subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                }
                                if (selected) {
                                    Icon(Icons.Rounded.CheckCircle, "Selected", tint = TextPrimary, modifier = Modifier.size(19.dp))
                                }
                            }
                        }

                        HorizontalDivider(thickness = 0.6.dp, color = GlassHairline, modifier = Modifier.padding(vertical = 6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Glass Density", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                            Text("${(settings.glassIntensity * 100).toInt()}%", style = LyvoraTextStyles.tabularTimestamp, color = TextSecondary)
                        }
                        Slider(
                            value = settings.glassIntensity,
                            onValueChange = onGlassIntensityChange,
                            valueRange = 0.5f..1.4f,
                            colors = SliderDefaults.colors(
                                thumbColor = TextPrimary,
                                activeTrackColor = TextPrimary,
                                inactiveTrackColor = Color.White.copy(alpha = 0.14f),
                            ),
                        )
                    }
                }
            }

            // Audio Quality
            item(key = "set_quality") {
                SettingsSectionLabel(icon = Icons.Rounded.HighQuality, title = "Audio Quality")
                Spacer(Modifier.height(10.dp))
                LiquidGlassCard(shape = LyvoraShapes.card, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        AudioQuality.entries.forEach { quality ->
                            val selected = settings.audioQuality == quality
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) Color.White.copy(alpha = 0.08f) else Color.Transparent)
                                    .clickable { onSelectAudioQuality(quality) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(quality.label, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                    Text(quality.subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                }
                                if (selected) {
                                    Icon(Icons.Rounded.CheckCircle, "Selected", tint = TextPrimary, modifier = Modifier.size(19.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Playback & Engine
            item(key = "set_playback") {
                SettingsSectionLabel(icon = Icons.Rounded.Equalizer, title = "Playback & Engine")
                Spacer(Modifier.height(10.dp))
                LiquidGlassCard(shape = LyvoraShapes.card, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        SettingsActionRow(
                            icon = Icons.Rounded.Equalizer,
                            title = "Equalizer & Bass Boost",
                            subtitle = "Active preset: ${settings.eqPresetName}",
                            onClick = onOpenEqualizer,
                            testTag = "settings_eq_row",
                        )
                        SettingsHairline()
                        SettingsActionRow(
                            icon = Icons.Rounded.Bedtime,
                            title = "Sleep Timer",
                            subtitle = if (sleepTimerOption == SleepTimerOption.OFF) "Off"
                            else if (sleepTimerRemainingMs > 0L) "${formatDuration(sleepTimerRemainingMs)} remaining"
                            else sleepTimerOption.label,
                            onClick = onOpenSleepTimer,
                            testTag = "settings_sleep_row",
                        )
                        SettingsHairline()
                        SettingsToggleRow("Gapless Playback", "Seamless transitions via Media3", settings.gaplessEnabled, onToggleGapless)
                        SettingsHairline()
                        SettingsToggleRow("Skip Silence", "Trim silent gaps automatically", settings.skipSilenceEnabled, onToggleSkipSilence)
                        SettingsHairline()
                        SettingsToggleRow("Autoplay Similar", "Continue when the queue finishes", settings.autoplayEnabled, onToggleAutoplay)
                        SettingsHairline()
                        SettingsToggleRow("Auto-Scroll Lyrics", "Follow playback position smoothly", settings.lyricsAutoScroll, onToggleLyricsAutoScroll, Icons.Rounded.Lyrics)
                    }
                }
            }

            // Storage & Sources
            item(key = "set_storage") {
                SettingsSectionLabel(icon = Icons.Rounded.Storage, title = "Sources & Storage")
                Spacer(Modifier.height(10.dp))
                LiquidGlassCard(shape = LyvoraShapes.card, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        SettingsActionRow(Icons.Rounded.Refresh, "Scan Local MediaStore", "$localTrackCount device/imported tracks loaded", onScanDevice)
                        SettingsHairline()
                        SettingsActionRow(Icons.Rounded.FolderOpen, "Import Audio Files (SAF)", "Add MP3, FLAC, WAV, or M4A securely", onImportAudio)
                        SettingsHairline()
                        SettingsActionRow(Icons.Rounded.DeleteSweep, "Clear Stream & Temp Cache", "Currently using ${formatBytes(cacheSizeBytes)}", onClearCache)
                        SettingsHairline()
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
                                tint = if (youtubeAccount.isSignedIn) palette.primary else TextSecondary,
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
                                            append(" · Connected")
                                        }
                                    } else {
                                        "Not signed in · Tap to connect"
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
                                    Text("Sign Out", color = TextPrimary, style = MaterialTheme.typography.labelMedium)
                                }
                            } else {
                                Icon(Icons.Rounded.ChevronRight, null, tint = TextMuted)
                            }
                        }
                        SettingsHairline()
                        SettingsActionRow(Icons.Rounded.CloudQueue, "Streaming Adapters", "Modular provider architecture", onOpenStreamingProviders)
                        SettingsHairline()
                        SettingsActionRow(Icons.Rounded.BugReport, "Playback Diagnostics & Logs", diagnosticsSummary, onOpenDiagnostics, testTag = "settings_diagnostics_row")
                    }
                }
            }

            // About
            item(key = "set_about") {
                LiquidGlassCard(
                    onClick = onOpenAbout,
                    shape = LyvoraShapes.card,
                    modifier = Modifier.fillMaxWidth().testTag("settings_about_row"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Info, null, tint = TextSecondary, modifier = Modifier.size(21.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("About LYVORA", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text("Version 1.0 · Black Liquid Glass Edition", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        Icon(Icons.Rounded.ChevronRight, null, tint = TextMuted)
                    }
                }
            }
        }

        CollapsingGlassHeader(
            title = "Settings",
            collapseProgress = headerCollapse,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

@Composable
private fun SettingsHairline() {
    HorizontalDivider(
        thickness = 0.6.dp,
        color = GlassHairline,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

@Composable
private fun SettingsSectionLabel(icon: ImageVector, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp)) {
        Icon(icon, null, tint = TextSecondary, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            title.uppercase(),
            style = LyvoraTextStyles.eyebrow,
            color = TextSecondary,
        )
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
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = TextMuted)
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
            Icon(leadingIcon, null, tint = TextSecondary, modifier = Modifier.size(20.dp))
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
                checkedThumbColor = ObsidianBlack,
                checkedTrackColor = TextPrimary,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = Color.White.copy(alpha = 0.08f),
                uncheckedBorderColor = Color.White.copy(alpha = 0.16f),
            ),
        )
    }
}
