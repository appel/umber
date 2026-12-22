package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppearanceSettings
import com.example.model.CalmPalette
import com.example.model.NoiseTone
import com.example.model.ThemeMode
import com.example.model.VisualizerStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.umberDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "umber_preferences")

data class PersistedAudioPrefs(
  val volume: Float = 0.65f,
  val tone: NoiseTone = NoiseTone.WARM,
)

class UserPreferencesRepository(private val context: Context) {

  val appearanceFlow: Flow<AppearanceSettings> =
    context.umberDataStore.data.map { prefs ->
      AppearanceSettings(
        themeMode =
          prefs[KEY_THEME_MODE]?.let { name ->
            runCatching { ThemeMode.valueOf(name) }.getOrNull()
          } ?: ThemeMode.DARK,
        useDynamicColor = prefs[KEY_USE_DYNAMIC_COLOR] ?: true,
        palette =
          prefs[KEY_PALETTE]?.let { name ->
            runCatching { CalmPalette.valueOf(name) }.getOrNull()
          } ?: CalmPalette.UMBER,
        visualizerStyle =
          prefs[KEY_VISUALIZER_STYLE]?.let { name ->
            runCatching { VisualizerStyle.valueOf(name) }.getOrNull()
          } ?: VisualizerStyle.RESONANCE,
      )
    }

  val audioPrefsFlow: Flow<PersistedAudioPrefs> =
    context.umberDataStore.data.map { prefs ->
      PersistedAudioPrefs(
        volume = (prefs[KEY_VOLUME] ?: 0.65f).coerceIn(0f, 1f),
        tone =
          prefs[KEY_TONE]?.let { name ->
            runCatching { NoiseTone.valueOf(name) }.getOrNull()
          } ?: NoiseTone.WARM,
      )
    }

  suspend fun setThemeMode(mode: ThemeMode) {
    context.umberDataStore.edit { it[KEY_THEME_MODE] = mode.name }
  }

  suspend fun setUseDynamicColor(enabled: Boolean) {
    context.umberDataStore.edit { it[KEY_USE_DYNAMIC_COLOR] = enabled }
  }

  suspend fun setPalette(palette: CalmPalette) {
    context.umberDataStore.edit { it[KEY_PALETTE] = palette.name }
  }

  suspend fun setVisualizerStyle(style: VisualizerStyle) {
    context.umberDataStore.edit { it[KEY_VISUALIZER_STYLE] = style.name }
  }

  suspend fun setVolume(volume: Float) {
    context.umberDataStore.edit { it[KEY_VOLUME] = volume.coerceIn(0f, 1f) }
  }

  suspend fun setTone(tone: NoiseTone) {
    context.umberDataStore.edit { it[KEY_TONE] = tone.name }
  }

  companion object {
    private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
    private val KEY_USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
    private val KEY_PALETTE = stringPreferencesKey("calm_palette")
    private val KEY_VISUALIZER_STYLE = stringPreferencesKey("visualizer_style")
    private val KEY_VOLUME = floatPreferencesKey("volume")
    private val KEY_TONE = stringPreferencesKey("noise_tone")
  }
}
