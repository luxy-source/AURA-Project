package com.example.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import com.example.data.model.EqualizerBand
import com.example.data.model.EqualizerState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt

/**
 * Safely wraps Android's hardware/software Equalizer & BassBoost AudioEffects attached to
 * ExoPlayer's audioSessionId. Degrades gracefully on emulators/devices without AudioEffect support.
 */
class EqualizerManager {

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var currentSessionId: Int = 0

    private val _state = MutableStateFlow(EqualizerState())
    val state: StateFlow<EqualizerState> = _state.asStateFlow()

    fun attachToSession(sessionId: Int) {
        if (sessionId <= 0 || sessionId == currentSessionId) return
        releaseEffects()
        currentSessionId = sessionId

        var supported = false
        runCatching {
            val eq = Equalizer(0, sessionId)
            val range = eq.bandLevelRange // millibels, e.g. [-1500, 1500]
            val minDb = range[0] / 100f
            val maxDb = range[1] / 100f
            val numBands = eq.numberOfBands.toInt().coerceIn(0, 5)
            val currentBands = _state.value.bands

            val hardwareBands = (0 until numBands).map { idx ->
                val hz = eq.getCenterFreq(idx.toShort()) / 1000
                val label = if (hz >= 1000) {
                    val khz = hz / 1000f
                    if (khz % 1f == 0f) "${khz.toInt()}kHz" else String.format("%.1fkHz", khz)
                } else {
                    "${hz}Hz"
                }
                val desiredDb = currentBands.getOrNull(idx)?.levelDb ?: 0f
                val clampedDb = desiredDb.coerceIn(minDb, maxDb)
                eq.setBandLevel(idx.toShort(), (clampedDb * 100f).roundToInt().toShort())
                EqualizerBand(
                    index = idx,
                    centerFreqHz = hz,
                    label = label,
                    levelDb = clampedDb,
                )
            }
            eq.enabled = _state.value.isEnabled
            equalizer = eq
            supported = hardwareBands.isNotEmpty()
            _state.update {
                it.copy(
                    isSupported = supported,
                    bands = if (hardwareBands.isNotEmpty()) hardwareBands else it.bands,
                    minDb = minDb,
                    maxDb = maxDb,
                )
            }
        }

        runCatching {
            val bb = BassBoost(0, sessionId)
            bb.enabled = _state.value.isEnabled
            if (bb.strengthSupported) {
                bb.setStrength((_state.value.bassBoostPercent * 1000f).roundToInt().toShort())
            }
            bassBoost = bb
        }
    }

    fun applyPersistedState(
        enabled: Boolean,
        presetName: String,
        bandLevels: List<Float>,
        bassBoostPercent: Float,
    ) {
        _state.update { current ->
            val updatedBands = current.bands.mapIndexed { idx, band ->
                val level = bandLevels.getOrElse(idx) { band.levelDb }
                    .coerceIn(current.minDb, current.maxDb)
                runCatching {
                    equalizer?.setBandLevel(idx.toShort(), (level * 100f).roundToInt().toShort())
                }
                band.copy(levelDb = level)
            }
            runCatching {
                equalizer?.enabled = enabled
                bassBoost?.enabled = enabled
                if (bassBoost?.strengthSupported == true) {
                    bassBoost?.setStrength((bassBoostPercent * 1000f).roundToInt().toShort())
                }
            }
            current.copy(
                isEnabled = enabled,
                presetName = presetName,
                bands = updatedBands,
                bassBoostPercent = bassBoostPercent.coerceIn(0f, 1f),
            )
        }
    }

    fun setEnabled(enabled: Boolean) {
        _state.update { it.copy(isEnabled = enabled) }
        runCatching {
            equalizer?.enabled = enabled
            bassBoost?.enabled = enabled
        }
    }

    fun setBandLevel(bandIndex: Int, levelDb: Float) {
        val current = _state.value
        val clamped = levelDb.coerceIn(current.minDb, current.maxDb)
        val updatedBands = current.bands.mapIndexed { idx, band ->
            if (idx == bandIndex) band.copy(levelDb = clamped) else band
        }
        _state.update {
            it.copy(
                presetName = "Custom",
                bands = updatedBands,
            )
        }
        runCatching {
            equalizer?.setBandLevel(bandIndex.toShort(), (clamped * 100f).roundToInt().toShort())
        }
    }

    fun applyPreset(presetName: String) {
        val values = EqualizerState.presets[presetName] ?: return
        val current = _state.value
        val updatedBands = current.bands.mapIndexed { idx, band ->
            val clamped = values.getOrElse(idx) { 0f }.coerceIn(current.minDb, current.maxDb)
            runCatching {
                equalizer?.setBandLevel(idx.toShort(), (clamped * 100f).roundToInt().toShort())
            }
            band.copy(levelDb = clamped)
        }
        _state.update {
            it.copy(
                presetName = presetName,
                bands = updatedBands,
            )
        }
    }

    fun setBassBoost(percent: Float) {
        val clamped = percent.coerceIn(0f, 1f)
        _state.update { it.copy(bassBoostPercent = clamped) }
        runCatching {
            if (bassBoost?.strengthSupported == true) {
                bassBoost?.setStrength((clamped * 1000f).roundToInt().toShort())
            }
        }
    }

    fun releaseEffects() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
        currentSessionId = 0
    }
}
