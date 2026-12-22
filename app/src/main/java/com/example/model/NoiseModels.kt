package com.example.model

enum class NoiseTone(
  val cutoffHz: Float,
  val leakFactor: Float,
  val makeupGain: Float,
) {
  DEEP(cutoffHz = 210f, leakFactor = 0.015f, makeupGain = 4.2f),
  WARM(cutoffHz = 380f, leakFactor = 0.022f, makeupGain = 3.4f),
  VELVET(cutoffHz = 620f, leakFactor = 0.032f, makeupGain = 2.8f),
}

enum class VisualizerStyle {
  RESONANCE,
  HORIZON,
  RIPPLES,
}

enum class ThemeMode {
  DARK,
  LIGHT,
  SYSTEM,
}

enum class CalmPalette {
  UMBER,
  SLATE,
  SAGE,
}

data class AudioTelemetry(
  val energy: Float = 0f,
  val subEnergy: Float = 0f,
  val midEnergy: Float = 0f,
  val airEnergy: Float = 0f,
  val waveSamples: FloatArray = FloatArray(48),
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is AudioTelemetry) return false
    return energy == other.energy &&
      subEnergy == other.subEnergy &&
      midEnergy == other.midEnergy &&
      airEnergy == other.airEnergy &&
      waveSamples.contentEquals(other.waveSamples)
  }

  override fun hashCode(): Int {
    var result = energy.hashCode()
    result = 31 * result + subEnergy.hashCode()
    result = 31 * result + midEnergy.hashCode()
    result = 31 * result + airEnergy.hashCode()
    result = 31 * result + waveSamples.contentHashCode()
    return result
  }
}

data class PlaybackState(
  val isPlaying: Boolean = false,
  val volume: Float = 0.65f,
  val isMuted: Boolean = false,
  val tone: NoiseTone = NoiseTone.WARM,
  val sleepTimerDurationMinutes: Int? = null,
  val sleepTimerRemainingSeconds: Int? = null,
) {
  val effectiveVolume: Float
    get() = if (isMuted) 0f else volume
}

data class AppearanceSettings(
  val themeMode: ThemeMode = ThemeMode.DARK,
  val useDynamicColor: Boolean = true,
  val palette: CalmPalette = CalmPalette.UMBER,
  val visualizerStyle: VisualizerStyle = VisualizerStyle.RESONANCE,
)
