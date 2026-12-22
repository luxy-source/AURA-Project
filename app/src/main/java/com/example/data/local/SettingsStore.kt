package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AudioQuality
import com.example.data.model.ThemePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.auraDataStore: DataStore<Preferences> by preferencesDataStore(name = "aura_settings")

data class UserSettings(
    val themePreset: ThemePreset = ThemePreset.LIQUID_VIOLET,
    val glassIntensity: Float = 1.0f,
    val audioQuality: AudioQuality = AudioQuality.LOSSLESS,
    val gaplessEnabled: Boolean = true,
    val skipSilenceEnabled: Boolean = false,
    val autoplayEnabled: Boolean = true,
    val lyricsAutoScroll: Boolean = true,
    val showLyricsTranslationHints: Boolean = false,
    val eqEnabled: Boolean = true,
    val eqPresetName: String = "Deep Glass",
    val eqBandLevels: List<Float> = listOf(3.5f, 1.5f, -0.5f, 2.5f, 4.0f),
    val bassBoostPercent: Float = 0.25f,
    val userName: String = "Listener",
)

class SettingsStore(private val context: Context) {

    private object Keys {
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val GLASS_INTENSITY = floatPreferencesKey("glass_intensity")
        val AUDIO_QUALITY = stringPreferencesKey("audio_quality")
        val GAPLESS = booleanPreferencesKey("gapless_enabled")
        val SKIP_SILENCE = booleanPreferencesKey("skip_silence_enabled")
        val AUTOPLAY = booleanPreferencesKey("autoplay_enabled")
        val LYRICS_AUTO_SCROLL = booleanPreferencesKey("lyrics_auto_scroll")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val EQ_BANDS = stringPreferencesKey("eq_bands")
        val BASS_BOOST = floatPreferencesKey("bass_boost")
        val USER_NAME = stringPreferencesKey("user_name")
    }

    val settings: Flow<UserSettings> = context.auraDataStore.data.map { prefs ->
        val themeName = prefs[Keys.THEME_PRESET] ?: ThemePreset.LIQUID_VIOLET.name
        val qualityName = prefs[Keys.AUDIO_QUALITY] ?: AudioQuality.LOSSLESS.name
        val bandsRaw = prefs[Keys.EQ_BANDS]
        val parsedBands = bandsRaw
            ?.split(",")
            ?.mapNotNull { it.toFloatOrNull() }
            ?.takeIf { it.size == 5 }
            ?: listOf(3.5f, 1.5f, -0.5f, 2.5f, 4.0f)

        UserSettings(
            themePreset = runCatching { ThemePreset.valueOf(themeName) }.getOrDefault(ThemePreset.LIQUID_VIOLET),
            glassIntensity = prefs[Keys.GLASS_INTENSITY] ?: 1.0f,
            audioQuality = runCatching { AudioQuality.valueOf(qualityName) }.getOrDefault(AudioQuality.LOSSLESS),
            gaplessEnabled = prefs[Keys.GAPLESS] ?: true,
            skipSilenceEnabled = prefs[Keys.SKIP_SILENCE] ?: false,
            autoplayEnabled = prefs[Keys.AUTOPLAY] ?: true,
            lyricsAutoScroll = prefs[Keys.LYRICS_AUTO_SCROLL] ?: true,
            eqEnabled = prefs[Keys.EQ_ENABLED] ?: true,
            eqPresetName = prefs[Keys.EQ_PRESET] ?: "Deep Glass",
            eqBandLevels = parsedBands,
            bassBoostPercent = prefs[Keys.BASS_BOOST] ?: 0.25f,
            userName = prefs[Keys.USER_NAME] ?: "Listener",
        )
    }

    suspend fun setThemePreset(preset: ThemePreset) {
        context.auraDataStore.edit { it[Keys.THEME_PRESET] = preset.name }
    }

    suspend fun setGlassIntensity(intensity: Float) {
        context.auraDataStore.edit { it[Keys.GLASS_INTENSITY] = intensity.coerceIn(0.4f, 1.5f) }
    }

    suspend fun setAudioQuality(quality: AudioQuality) {
        context.auraDataStore.edit { it[Keys.AUDIO_QUALITY] = quality.name }
    }

    suspend fun setGaplessEnabled(enabled: Boolean) {
        context.auraDataStore.edit { it[Keys.GAPLESS] = enabled }
    }

    suspend fun setSkipSilenceEnabled(enabled: Boolean) {
        context.auraDataStore.edit { it[Keys.SKIP_SILENCE] = enabled }
    }

    suspend fun setAutoplayEnabled(enabled: Boolean) {
        context.auraDataStore.edit { it[Keys.AUTOPLAY] = enabled }
    }

    suspend fun setLyricsAutoScroll(enabled: Boolean) {
        context.auraDataStore.edit { it[Keys.LYRICS_AUTO_SCROLL] = enabled }
    }

    suspend fun setEqEnabled(enabled: Boolean) {
        context.auraDataStore.edit { it[Keys.EQ_ENABLED] = enabled }
    }

    suspend fun setEqState(presetName: String, bands: List<Float>) {
        context.auraDataStore.edit {
            it[Keys.EQ_PRESET] = presetName
            it[Keys.EQ_BANDS] = bands.joinToString(",")
        }
    }

    suspend fun setBassBoost(percent: Float) {
        context.auraDataStore.edit { it[Keys.BASS_BOOST] = percent.coerceIn(0f, 1f) }
    }

    suspend fun setUserName(name: String) {
        context.auraDataStore.edit { it[Keys.USER_NAME] = name.trim().ifEmpty { "Listener" } }
    }
}
