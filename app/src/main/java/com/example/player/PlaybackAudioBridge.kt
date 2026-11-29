package com.example.player

import androidx.media3.common.Player
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-local bridge connecting the in-process ExoPlayer inside PlaybackService
 * with Equalizer AudioFX and Voice-Over volume ducking.
 */
object PlaybackAudioBridge {
    private val _audioSessionId = MutableStateFlow(0)
    val audioSessionId: StateFlow<Int> = _audioSessionId.asStateFlow()

    @Volatile
    private var activePlayer: Player? = null

    fun attachPlayer(player: Player?, sessionId: Int) {
        activePlayer = player
        if (sessionId > 0) {
            _audioSessionId.value = sessionId
        }
    }

    fun updateAudioSessionId(sessionId: Int) {
        if (sessionId > 0) {
            _audioSessionId.value = sessionId
        }
    }

    fun setPlayerVolume(volume: Float) {
        activePlayer?.let { player ->
            runCatching { player.volume = volume.coerceIn(0f, 1f) }
        }
    }

    fun getPlayerVolume(): Float {
        return runCatching { activePlayer?.volume ?: 1f }.getOrDefault(1f)
    }
}
