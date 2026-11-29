package com.example.player

import android.media.audiofx.Equalizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class EqualizerBandUi(
    val index: Int,
    val centerFreqHz: Int,
    val levelMb: Int
)

data class EqualizerUiState(
    val enabled: Boolean = false,
    val minLevelMb: Int = -1500,
    val maxLevelMb: Int = 1500,
    val presets: List<String> = listOf("Normal", "Bass Boost", "Vocal", "Cinema", "Rock", "Classical"),
    val selectedPresetIndex: Int = 0,
    val bands: List<EqualizerBandUi> = listOf(
        EqualizerBandUi(0, 60, 0),
        EqualizerBandUi(1, 230, 0),
        EqualizerBandUi(2, 910, 0),
        EqualizerBandUi(3, 3600, 0),
        EqualizerBandUi(4, 14000, 0)
    )
)

class AudioEqualizerManager {

    private var equalizer: Equalizer? = null
    private var attachedSessionId: Int = 0

    private val _state = MutableStateFlow(EqualizerUiState())
    val state: StateFlow<EqualizerUiState> = _state.asStateFlow()

    fun attachToSession(sessionId: Int) {
        if (sessionId <= 0 || sessionId == attachedSessionId) return
        release()
        attachedSessionId = sessionId
        runCatching {
            val eq = Equalizer(0, sessionId)
            eq.enabled = _state.value.enabled
            equalizer = eq

            val bandRange = eq.bandLevelRange
            val minMb = bandRange.getOrNull(0)?.toInt() ?: -1500
            val maxMb = bandRange.getOrNull(1)?.toInt() ?: 1500
            val numBands = eq.numberOfBands.toInt().coerceAtLeast(1)
            val bands = (0 until numBands).map { idx ->
                EqualizerBandUi(
                    index = idx,
                    centerFreqHz = (eq.getCenterFreq(idx.toShort()) / 1000).coerceAtLeast(1),
                    levelMb = eq.getBandLevel(idx.toShort()).toInt()
                )
            }
            val numPresets = eq.numberOfPresets.toInt()
            val presetNames = if (numPresets > 0) {
                (0 until numPresets).map { eq.getPresetName(it.toShort()) }
            } else {
                _state.value.presets
            }
            _state.update {
                it.copy(
                    minLevelMb = minMb,
                    maxLevelMb = maxMb,
                    bands = bands,
                    presets = presetNames
                )
            }
        }
    }

    fun setEnabled(enabled: Boolean) {
        runCatching { equalizer?.enabled = enabled }
        _state.update { it.copy(enabled = enabled) }
    }

    fun selectPreset(index: Int) {
        val eq = equalizer
        val current = _state.value
        if (eq != null && index in 0 until eq.numberOfPresets) {
            runCatching {
                eq.enabled = true
                eq.usePreset(index.toShort())
                val updatedBands = (0 until eq.numberOfBands.toInt()).map { b ->
                    EqualizerBandUi(
                        index = b,
                        centerFreqHz = (eq.getCenterFreq(b.toShort()) / 1000).coerceAtLeast(1),
                        levelMb = eq.getBandLevel(b.toShort()).toInt()
                    )
                }
                _state.update {
                    it.copy(enabled = true, selectedPresetIndex = index, bands = updatedBands)
                }
                return
            }
        }

        // Software fallback curve values if hardware Equalizer isn't bound yet
        val curve = when (index) {
            1 -> listOf(700, 450, 100, -100, -150) // Bass Boost
            2 -> listOf(-200, 100, 550, 450, 100)  // Vocal
            3 -> listOf(400, 200, 0, 250, 450)     // Cinema
            4 -> listOf(500, 200, -150, 300, 500)  // Rock
            5 -> listOf(350, 150, -50, 250, 400)   // Classical
            else -> listOf(0, 0, 0, 0, 0)
        }
        val updatedBands = current.bands.mapIndexed { i, band ->
            band.copy(levelMb = curve.getOrElse(i) { 0 })
        }
        _state.update {
            it.copy(enabled = true, selectedPresetIndex = index, bands = updatedBands)
        }
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        val current = _state.value
        val clamped = levelMb.coerceIn(current.minLevelMb, current.maxLevelMb)
        runCatching {
            equalizer?.enabled = true
            equalizer?.setBandLevel(bandIndex.toShort(), clamped.toShort())
        }
        val updated = current.bands.map {
            if (it.index == bandIndex) it.copy(levelMb = clamped) else it
        }
        _state.update { it.copy(enabled = true, bands = updated) }
    }

    fun release() {
        runCatching { equalizer?.release() }
        equalizer = null
        attachedSessionId = 0
    }
}
