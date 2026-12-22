package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.BrownNoiseService
import com.example.audio.PlaybackRepository
import com.example.data.UserPreferencesRepository
import com.example.model.AppearanceSettings
import com.example.model.AudioTelemetry
import com.example.model.CalmPalette
import com.example.model.NoiseTone
import com.example.model.PlaybackState
import com.example.model.ThemeMode
import com.example.model.VisualizerStyle
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MainUiState(
  val playback: PlaybackState = PlaybackState(),
  val appearance: AppearanceSettings = AppearanceSettings(),
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
  private val appContext = application.applicationContext
  private val preferencesRepository = UserPreferencesRepository(appContext)

  val uiState: StateFlow<MainUiState> =
    combine(
        PlaybackRepository.playbackState,
        preferencesRepository.appearanceFlow,
      ) { playback, appearance ->
        MainUiState(playback = playback, appearance = appearance)
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MainUiState(),
      )

  val telemetry: StateFlow<AudioTelemetry> = PlaybackRepository.telemetry

  init {
    viewModelScope.launch {
      val savedAudio = preferencesRepository.audioPrefsFlow.first()
      if (!PlaybackRepository.playbackState.value.isPlaying) {
        PlaybackRepository.updateVolume(savedAudio.volume)
        PlaybackRepository.updateTone(savedAudio.tone)
      }
    }
  }

  fun togglePlayback() {
    if (PlaybackRepository.playbackState.value.isPlaying) {
      BrownNoiseService.sendPause(appContext)
    } else {
      BrownNoiseService.sendPlay(appContext)
    }
  }

  fun setVolume(volume: Float) {
    PlaybackRepository.updateVolume(volume)
  }

  fun persistVolume(volume: Float) {
    viewModelScope.launch { preferencesRepository.setVolume(volume) }
  }

  fun toggleMute() {
    val nextMuted = !PlaybackRepository.playbackState.value.isMuted
    PlaybackRepository.updateMuted(nextMuted)
  }

  fun setTone(tone: NoiseTone) {
    PlaybackRepository.updateTone(tone)
    viewModelScope.launch { preferencesRepository.setTone(tone) }
  }

  fun setSleepTimer(minutes: Int?) {
    BrownNoiseService.sendSleepTimer(appContext, minutes)
  }

  fun setThemeMode(mode: ThemeMode) {
    viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
  }

  fun setUseDynamicColor(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setUseDynamicColor(enabled) }
  }

  fun setPalette(palette: CalmPalette) {
    viewModelScope.launch { preferencesRepository.setPalette(palette) }
  }

  fun setVisualizerStyle(style: VisualizerStyle) {
    viewModelScope.launch { preferencesRepository.setVisualizerStyle(style) }
  }
}
