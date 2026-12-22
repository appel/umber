package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import com.example.model.AudioTelemetry
import com.example.model.NoiseTone
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Lock-free real-time stereo Brownian (red) noise synthesizer.
 * Generates warm, DC-blocked, softly decorrelated stereo brown noise directly into AudioTrack
 * and emits per-frame audio telemetry so visualizers pulse in genuine sync with the sound.
 */
class BrownNoiseEngine(
  private val onTelemetry: (AudioTelemetry) -> Unit,
) {
  private val isRunning = AtomicBoolean(false)
  private val isFadingOut = AtomicBoolean(false)

  @Volatile private var targetVolume: Float = 0.65f
  @Volatile private var isMuted: Boolean = false
  @Volatile private var isDucked: Boolean = false
  @Volatile private var tone: NoiseTone = NoiseTone.WARM
  @Volatile private var fadeOutRatePerSample: Float = 1f / (SAMPLE_RATE * 0.32f)

  private var audioThread: Thread? = null

  fun setVolume(volume: Float) {
    targetVolume = volume.coerceIn(0f, 1f)
  }

  fun setMuted(muted: Boolean) {
    isMuted = muted
  }

  fun setDucked(ducked: Boolean) {
    isDucked = ducked
  }

  fun setTone(newTone: NoiseTone) {
    tone = newTone
  }

  fun start() {
    isFadingOut.set(false)
    if (isRunning.getAndSet(true)) return

    audioThread =
      Thread(
        {
          Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
          runAudioLoop()
        },
        "UmberBrownNoiseThread",
      ).apply {
        isDaemon = true
        start()
      }
  }

  fun stopGracefully(fadeSeconds: Float = 0.30f) {
    if (!isRunning.get()) return
    fadeOutRatePerSample = 1f / (SAMPLE_RATE * fadeSeconds.coerceAtLeast(0.05f))
    isFadingOut.set(true)
  }

  fun stopImmediately() {
    isRunning.set(false)
    isFadingOut.set(false)
    audioThread?.interrupt()
    audioThread = null
    onTelemetry(AudioTelemetry())
  }

  private fun runAudioLoop() {
    val minBufBytes =
      AudioTrack.getMinBufferSize(
        SAMPLE_RATE,
        AudioFormat.CHANNEL_OUT_STEREO,
        AudioFormat.ENCODING_PCM_16BIT,
      )
    val bufferBytes = maxOf(minBufBytes * 2, FRAMES_PER_CHUNK * 4 * 2)

    val audioTrack =
      try {
        AudioTrack.Builder()
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
              .build()
          )
          .setAudioFormat(
            AudioFormat.Builder()
              .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
              .setSampleRate(SAMPLE_RATE)
              .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
              .build()
          )
          .setBufferSizeInBytes(bufferBytes)
          .setTransferMode(AudioTrack.MODE_STREAM)
          .build()
      } catch (_: Exception) {
        isRunning.set(false)
        onTelemetry(AudioTelemetry())
        return
      }

    val pcmBuffer = ShortArray(FRAMES_PER_CHUNK * 2)
    val wavePoints = FloatArray(WAVE_POINT_COUNT)

    // Independent fast PRNG seeds for left & right stereo channels
    var seedL = (System.nanoTime().toInt() or 1) xor 0x6D2B79F5
    var seedR = ((System.nanoTime() ushr 16).toInt() or 1) xor 0x1B873593

    // Brownian integrator states
    var brownL = 0f
    var brownR = 0f

    // Gentle DC blocker (~22Hz high-pass) to protect drivers and keep sub-bass clean
    var dcPrevInL = 0f
    var dcPrevOutL = 0f
    var dcPrevInR = 0f
    var dcPrevOutR = 0f
    val dcCoeff = 0.9968f

    // Tone shaping low-pass filter states
    var lpL = 0f
    var lpR = 0f

    // Telemetry band-splitting 1-pole filters on mono mix
    var subFilter = 0f
    var midFilter = 0f
    val subAlpha = onePoleAlpha(110f)
    val midAlpha = onePoleAlpha(440f)

    // Smoothed envelope followers for calm, organic visualizer motion
    var smoothEnergy = 0f
    var smoothSub = 0f
    var smoothMid = 0f
    var smoothAir = 0f

    // Smooth gain & play/pause envelope ramping (eliminates clicks/zipper noise)
    var envelope = 0f
    var currentGain = computePerceptualGain()
    val fadeInStep = 1f / (SAMPLE_RATE * 0.45f)

    try {
      audioTrack.play()

      while (isRunning.get()) {
        val currentTone = tone
        val leak = currentTone.leakFactor
        val leakDenom = 1f + leak
        val lpAlpha = onePoleAlpha(currentTone.cutoffHz)
        val makeup = currentTone.makeupGain
        val desiredGain = computePerceptualGain()
        val fadingOut = isFadingOut.get()
        val fadeOutStep = fadeOutRatePerSample

        var sumSqTotal = 0.0
        var sumSqSub = 0.0
        var sumSqMid = 0.0
        var sumSqAir = 0.0
        val waveStride = FRAMES_PER_CHUNK / WAVE_POINT_COUNT
        var waveIndex = 0
        var waveAccum = 0f
        var waveCount = 0

        for (frame in 0 until FRAMES_PER_CHUNK) {
          // Update play/pause envelope
          if (fadingOut) {
            envelope = (envelope - fadeOutStep).coerceAtLeast(0f)
          } else {
            envelope = (envelope + fadeInStep).coerceAtMost(1f)
          }

          // Smooth perceptual volume transition
          currentGain += (desiredGain - currentGain) * 0.0012f
          val totalGain = currentGain * envelope

          // Fast XorShift32 white noise in [-1f, 1f]
          seedL = xorshift32(seedL)
          seedR = xorshift32(seedR)
          val whiteL = (seedL.toFloat() / Int.MAX_VALUE.toFloat())
          val whiteR = (seedR.toFloat() / Int.MAX_VALUE.toFloat())

          // Leaky Brownian integration
          brownL = (brownL + leak * whiteL) / leakDenom
          brownR = (brownR + leak * whiteR) / leakDenom

          // Soft safety clamp against extreme random walk excursion
          if (brownL > 1.2f) brownL = 1.2f else if (brownL < -1.2f) brownL = -1.2f
          if (brownR > 1.2f) brownR = 1.2f else if (brownR < -1.2f) brownR = -1.2f

          // DC blocking filter
          val hpL = brownL - dcPrevInL + dcCoeff * dcPrevOutL
          dcPrevInL = brownL
          dcPrevOutL = hpL

          val hpR = brownR - dcPrevInR + dcCoeff * dcPrevOutR
          dcPrevInR = brownR
          dcPrevOutR = hpR

          // Warmth tone low-pass filter
          lpL += lpAlpha * (hpL - lpL)
          lpR += lpAlpha * (hpR - lpR)

          // Gentle stereo cross-feed for spacious, soothing binaural field
          val rawL = (lpL * 0.80f + lpR * 0.20f) * makeup
          val rawR = (lpR * 0.80f + lpL * 0.20f) * makeup

          // Soft tanh saturation prevents harsh clipping even at 100% volume
          val outL = tanh((rawL * totalGain).toDouble()).toFloat() * 0.92f
          val outR = tanh((rawR * totalGain).toDouble()).toFloat() * 0.92f

          val idx = frame * 2
          pcmBuffer[idx] = (outL * Short.MAX_VALUE).toInt().coerceIn(-32768, 32767).toShort()
          pcmBuffer[idx + 1] = (outR * Short.MAX_VALUE).toInt().coerceIn(-32768, 32767).toShort()

          // Live telemetry analysis from the actual rendered stereo audio
          val mono = (outL + outR) * 0.5f
          subFilter += subAlpha * (mono - subFilter)
          midFilter += midAlpha * (mono - midFilter)
          val subBand = subFilter
          val midBand = midFilter - subFilter
          val airBand = mono - midFilter

          sumSqTotal += (mono * mono).toDouble()
          sumSqSub += (subBand * subBand).toDouble()
          sumSqMid += (midBand * midBand).toDouble()
          sumSqAir += (airBand * airBand).toDouble()

          waveAccum += mono
          waveCount++
          if (waveCount >= waveStride && waveIndex < WAVE_POINT_COUNT) {
            wavePoints[waveIndex] = (waveAccum / waveCount * 3.8f).coerceIn(-1f, 1f)
            waveIndex++
            waveAccum = 0f
            waveCount = 0
          }
        }

        audioTrack.write(pcmBuffer, 0, pcmBuffer.size, AudioTrack.WRITE_BLOCKING)

        // Normalize RMS values into expressive [0..1] range for calm visual modulation
        val rmsTotal = sqrt(sumSqTotal / FRAMES_PER_CHUNK).toFloat()
        val rmsSub = sqrt(sumSqSub / FRAMES_PER_CHUNK).toFloat()
        val rmsMid = sqrt(sumSqMid / FRAMES_PER_CHUNK).toFloat()
        val rmsAir = sqrt(sumSqAir / FRAMES_PER_CHUNK).toFloat()

        val normEnergy = (rmsTotal * 3.4f).coerceIn(0f, 1f)
        val normSub = (rmsSub * 4.4f).coerceIn(0f, 1f)
        val normMid = (rmsMid * 6.2f).coerceIn(0f, 1f)
        val normAir = (rmsAir * 9.5f).coerceIn(0f, 1f)

        // Smooth attack/release for velvety organic pulsing
        smoothEnergy = smoothFollow(smoothEnergy, normEnergy, attack = 0.22f, release = 0.12f)
        smoothSub = smoothFollow(smoothSub, normSub, attack = 0.18f, release = 0.10f)
        smoothMid = smoothFollow(smoothMid, normMid, attack = 0.26f, release = 0.15f)
        smoothAir = smoothFollow(smoothAir, normAir, attack = 0.30f, release = 0.18f)

        onTelemetry(
          AudioTelemetry(
            energy = smoothEnergy,
            subEnergy = smoothSub,
            midEnergy = smoothMid,
            airEnergy = smoothAir,
            waveSamples = wavePoints.copyOf(),
          )
        )

        if (fadingOut && envelope <= 0.0005f) {
          isRunning.set(false)
          isFadingOut.set(false)
          break
        }
      }
    } catch (_: InterruptedException) {
      // Stopped cleanly
    } finally {
      try {
        if (audioTrack.playState == AudioTrack.PLAYSTATE_PLAYING) {
          audioTrack.pause()
          audioTrack.flush()
          audioTrack.stop()
        }
      } catch (_: IllegalStateException) {
        // Ignore teardown race
      } finally {
        audioTrack.release()
      }
      isRunning.set(false)
      isFadingOut.set(false)
      onTelemetry(AudioTelemetry())
    }
  }

  private fun computePerceptualGain(): Float {
    if (isMuted) return 0f
    val v = targetVolume.coerceIn(0f, 1f)
    if (v <= 0.001f) return 0f
    val perceptual = v.pow(1.75f)
    return if (isDucked) perceptual * 0.25f else perceptual
  }

  private fun onePoleAlpha(cutoffHz: Float): Float {
    val rc = 1.0 / (2.0 * PI * cutoffHz.toDouble())
    val dt = 1.0 / SAMPLE_RATE.toDouble()
    return (1.0 - exp(-dt / rc)).toFloat().coerceIn(0.001f, 0.999f)
  }

  private fun smoothFollow(current: Float, target: Float, attack: Float, release: Float): Float {
    val coeff = if (target > current) attack else release
    val next = current + (target - current) * coeff
    return if (abs(next) < 0.0005f && target == 0f) 0f else next
  }

  private fun xorshift32(seed: Int): Int {
    var x = seed
    x = x xor (x shl 13)
    x = x xor (x ushr 17)
    x = x xor (x shl 5)
    return if (x == 0) 0x5A17C3 else x
  }

  companion object {
    private const val SAMPLE_RATE = 44_100
    private const val FRAMES_PER_CHUNK = 1024
    const val WAVE_POINT_COUNT = 48
  }
}
