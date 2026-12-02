package com.playlite.player.player

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.playlite.player.data.SavedEqConfig
import com.playlite.player.data.UserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class EqUiState(
    val isAvailable: Boolean = false,
    val enabled: Boolean = false,
    val minLevelMb: Int = -1500,
    val maxLevelMb: Int = 1500,
    val bandFreqHz: List<Int> = emptyList(),
    val bandLevelsMb: List<Int> = emptyList(),
    val presetNames: List<String> = emptyList(),
    val selectedPresetIndex: Int = -1,
    val bassBoostSupported: Boolean = false,
    val bassBoostStrength: Int = 0 // 0..1000
)

data class SleepTimerState(
    val isActive: Boolean = false,
    val remainingMs: Long = 0L,
    val stopAtEndOfTrack: Boolean = false
)

/**
 * Process-local bridge connecting PlaybackService's ExoPlayer to:
 * 1) Native Android Equalizer & BassBoost (zero extra battery/CPU overhead)
 * 2) Configurable Sleep Timer that stays active even with the screen turned off
 */
object AudioEffectsBridge {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var appPrefs: UserPreferences? = null
    private var attachedPlayer: ExoPlayer? = null
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var currentSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var sleepJob: Job? = null

    private val _eqState = MutableStateFlow(EqUiState())
    val eqState: StateFlow<EqUiState> = _eqState.asStateFlow()

    private val _sleepTimerState = MutableStateFlow(SleepTimerState())
    val sleepTimerState: StateFlow<SleepTimerState> = _sleepTimerState.asStateFlow()

    fun attachPlayer(context: Context, player: ExoPlayer) {
        appPrefs = UserPreferences(context)
        attachedPlayer = player
        val sessionId = player.audioSessionId
        if (sessionId != C.AUDIO_SESSION_ID_UNSET && sessionId != 0) {
            bindAudioSession(sessionId)
        }
    }

    fun onAudioSessionIdChanged(audioSessionId: Int) {
        if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId != 0) {
            bindAudioSession(audioSessionId)
        }
    }

    private fun bindAudioSession(sessionId: Int) {
        if (sessionId == currentSessionId && equalizer != null) return
        releaseEffects()
        currentSessionId = sessionId

        val saved = appPrefs?.getEqConfig() ?: SavedEqConfig()

        try {
            val eq = Equalizer(0, sessionId)
            val bands = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            val minMb = range[0].toInt()
            val maxMb = range[1].toInt()

            val freqs = (0 until bands).map { idx -> eq.getCenterFreq(idx.toShort()) / 1000 }
            val presets = (0 until eq.numberOfPresets.toInt()).map { idx ->
                eq.getPresetName(idx.toShort())
            }

            if (saved.presetIndex in presets.indices) {
                try {
                    eq.usePreset(saved.presetIndex.toShort())
                } catch (_: Exception) {
                }
            } else if (saved.bandLevelsMb.size == bands) {
                saved.bandLevelsMb.forEachIndexed { idx, level ->
                    eq.setBandLevel(idx.toShort(), level.coerceIn(minMb, maxMb).toShort())
                }
            }
            eq.enabled = saved.enabled
            equalizer = eq

            var bassSupported = false
            var bassStrength = saved.bassBoostStrength.coerceIn(0, 1000)
            try {
                val bb = BassBoost(0, sessionId)
                bassSupported = bb.strengthSupported
                if (bassSupported) {
                    bb.setStrength(bassStrength.toShort())
                } else {
                    bassStrength = 0
                }
                bb.enabled = saved.enabled && bassStrength > 0
                bassBoost = bb
            } catch (_: Exception) {
                bassBoost = null
                bassSupported = false
            }

            val currentLevels = (0 until bands).map { idx -> eq.getBandLevel(idx.toShort()).toInt() }
            _eqState.value = EqUiState(
                isAvailable = true,
                enabled = saved.enabled,
                minLevelMb = minMb,
                maxLevelMb = maxMb,
                bandFreqHz = freqs,
                bandLevelsMb = currentLevels,
                presetNames = presets,
                selectedPresetIndex = saved.presetIndex,
                bassBoostSupported = bassSupported,
                bassBoostStrength = bassStrength
            )
        } catch (_: Exception) {
            releaseEffects()
            _eqState.value = EqUiState(isAvailable = false)
        }
    }

    fun setEqEnabled(enabled: Boolean) {
        try {
            equalizer?.enabled = enabled
            val bass = _eqState.value.bassBoostStrength
            bassBoost?.enabled = enabled && bass > 0
        } catch (_: Exception) {
        }
        _eqState.update { it.copy(enabled = enabled) }
        persistEq()
    }

    fun selectPreset(presetIndex: Int) {
        val eq = equalizer ?: return
        try {
            eq.usePreset(presetIndex.toShort())
            if (!_eqState.value.enabled) {
                eq.enabled = true
                bassBoost?.enabled = _eqState.value.bassBoostStrength > 0
            }
            val bands = eq.numberOfBands.toInt()
            val levels = (0 until bands).map { idx -> eq.getBandLevel(idx.toShort()).toInt() }
            _eqState.update {
                it.copy(
                    enabled = true,
                    selectedPresetIndex = presetIndex,
                    bandLevelsMb = levels
                )
            }
            persistEq()
        } catch (_: Exception) {
        }
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        val eq = equalizer ?: return
        val state = _eqState.value
        val clamped = levelMb.coerceIn(state.minLevelMb, state.maxLevelMb)
        try {
            if (!state.enabled) {
                eq.enabled = true
                bassBoost?.enabled = state.bassBoostStrength > 0
            }
            eq.setBandLevel(bandIndex.toShort(), clamped.toShort())
            val updatedLevels = state.bandLevelsMb.toMutableList()
            if (bandIndex in updatedLevels.indices) {
                updatedLevels[bandIndex] = clamped
            }
            _eqState.update {
                it.copy(
                    enabled = true,
                    selectedPresetIndex = -1, // Custom
                    bandLevelsMb = updatedLevels
                )
            }
            persistEq()
        } catch (_: Exception) {
        }
    }

    fun setBassBoost(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        try {
            bassBoost?.let { bb ->
                if (bb.strengthSupported) {
                    bb.setStrength(clamped.toShort())
                    bb.enabled = _eqState.value.enabled && clamped > 0
                }
            }
        } catch (_: Exception) {
        }
        _eqState.update { it.copy(bassBoostStrength = clamped) }
        persistEq()
    }

    private fun persistEq() {
        val st = _eqState.value
        appPrefs?.saveEqConfig(
            SavedEqConfig(
                enabled = st.enabled,
                presetIndex = st.selectedPresetIndex,
                bandLevelsMb = st.bandLevelsMb,
                bassBoostStrength = st.bassBoostStrength
            )
        )
    }

    // --- Sleep Timer ---

    fun startSleepTimerMinutes(minutes: Int) {
        val safeMinutes = minutes.coerceIn(1, 300)
        appPrefs?.saveLastSleepTimerMinutes(safeMinutes)
        sleepJob?.cancel()
        val endTimeMs = System.currentTimeMillis() + safeMinutes * 60_000L
        _sleepTimerState.value = SleepTimerState(
            isActive = true,
            remainingMs = safeMinutes * 60_000L,
            stopAtEndOfTrack = false
        )

        sleepJob = scope.launch {
            while (isActive) {
                val remaining = (endTimeMs - System.currentTimeMillis()).coerceAtLeast(0L)
                _sleepTimerState.value = SleepTimerState(
                    isActive = true,
                    remainingMs = remaining,
                    stopAtEndOfTrack = false
                )
                if (remaining <= 0L) {
                    fadeOutAndPause()
                    break
                }
                delay(1_000L)
            }
        }
    }

    fun startSleepAtEndOfTrack() {
        sleepJob?.cancel()
        _sleepTimerState.value = SleepTimerState(
            isActive = true,
            remainingMs = 0L,
            stopAtEndOfTrack = true
        )
    }

    fun onTrackTransitionOrEnd(reason: Int) {
        if (!_sleepTimerState.value.isActive || !_sleepTimerState.value.stopAtEndOfTrack) return
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
            attachedPlayer?.pause()
            cancelSleepTimer()
        }
    }

    fun cancelSleepTimer() {
        sleepJob?.cancel()
        sleepJob = null
        _sleepTimerState.value = SleepTimerState()
    }

    private suspend fun fadeOutAndPause() {
        val player = attachedPlayer
        if (player != null && player.isPlaying) {
            val originalVolume = player.volume
            val steps = 10
            for (i in steps downTo 1) {
                player.volume = originalVolume * (i.toFloat() / steps.toFloat())
                delay(120L)
            }
            player.pause()
            player.volume = originalVolume
        }
        cancelSleepTimer()
    }

    private fun releaseEffects() {
        try {
            equalizer?.release()
        } catch (_: Exception) {
        }
        try {
            bassBoost?.release()
        } catch (_: Exception) {
        }
        equalizer = null
        bassBoost = null
        currentSessionId = C.AUDIO_SESSION_ID_UNSET
    }

    fun detachPlayer() {
        cancelSleepTimer()
        releaseEffects()
        attachedPlayer = null
    }
}
