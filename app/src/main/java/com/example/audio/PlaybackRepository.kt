package com.example.audio

import com.example.model.AudioTelemetry
import com.example.model.NoiseTone
import com.example.model.PlaybackState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Process-scoped reactive hub shared between BrownNoiseService and the UI ViewModel
 * so playback controls, sleep timer, and real-time audio telemetry remain synchronized.
 */
object PlaybackRepository {
  private val _playbackState = MutableStateFlow(PlaybackState())
  val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

  private val _telemetry = MutableStateFlow(AudioTelemetry())
  val telemetry: StateFlow<AudioTelemetry> = _telemetry.asStateFlow()

  fun updatePlaying(playing: Boolean) {
    _playbackState.update { it.copy(isPlaying = playing) }
  }

  fun updateVolume(volume: Float) {
    val clamped = volume.coerceIn(0f, 1f)
    _playbackState.update {
      it.copy(
        volume = clamped,
        isMuted = if (clamped > 0f && it.isMuted) false else it.isMuted,
      )
    }
  }

  fun updateMuted(muted: Boolean) {
    _playbackState.update { it.copy(isMuted = muted) }
  }

  fun updateTone(tone: NoiseTone) {
    _playbackState.update { it.copy(tone = tone) }
  }

  fun updateSleepTimer(durationMinutes: Int?, remainingSeconds: Int?) {
    _playbackState.update {
      it.copy(
        sleepTimerDurationMinutes = durationMinutes,
        sleepTimerRemainingSeconds = remainingSeconds,
      )
    }
  }

  fun updateTelemetry(telemetry: AudioTelemetry) {
    _telemetry.value = telemetry
  }
}
