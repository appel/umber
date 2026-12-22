package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.BrownNoiseEngine
import com.example.model.AudioTelemetry
import com.example.model.VisualizerStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private class AcousticPulse(
  var progress: Float = 0f,
  val intensity: Float = 0.5f,
  val speed: Float = 0.24f,
)

private data class AmbientMote(
  val baseAngle: Float,
  val radiusRatio: Float,
  val orbitSpeed: Float,
  val sizeDp: Float,
  val phase: Float,
)

/**
 * Custom audio-reactive calming visualizer driven by live PCM telemetry from BrownNoiseEngine.
 * Smoothly interpolates at display refresh rate so organic blooms, ribbons, and ripples breathe
 * directly in sync with the real-time brown noise output and volume level.
 */
@Composable
fun AcousticVisualizer(
  isPlaying: Boolean,
  effectiveVolume: Float,
  telemetry: AudioTelemetry,
  style: VisualizerStyle,
  onTogglePlayback: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val latestPlaying by rememberUpdatedState(isPlaying)
  val latestVolume by rememberUpdatedState(effectiveVolume)
  val latestTelemetry by rememberUpdatedState(telemetry)

  var phaseTime by remember { mutableFloatStateOf(0f) }
  var playMorph by remember { mutableFloatStateOf(if (isPlaying) 1f else 0f) }
  var smoothEnergy by remember { mutableFloatStateOf(0f) }
  var smoothSub by remember { mutableFloatStateOf(0f) }
  var smoothMid by remember { mutableFloatStateOf(0f) }
  var smoothAir by remember { mutableFloatStateOf(0f) }
  var subBaseline by remember { mutableFloatStateOf(0f) }
  var pulseCooldown by remember { mutableFloatStateOf(0f) }

  val smoothedWave = remember { FloatArray(BrownNoiseEngine.WAVE_POINT_COUNT) }
  val activePulses = remember { mutableStateListOf<AcousticPulse>() }
  val motes = remember {
    List(24) { index ->
      val goldenAngle = (index * 2.3999632f) % (2f * PI.toFloat())
      AmbientMote(
        baseAngle = goldenAngle,
        radiusRatio = 0.42f + (index % 7) * 0.085f,
        orbitSpeed = (if (index % 2 == 0) 1f else -1f) * (0.045f + (index % 5) * 0.015f),
        sizeDp = 1.6f + (index % 4) * 0.85f,
        phase = index * 0.73f,
      )
    }
  }

  LaunchedEffect(Unit) {
    var lastNanos = 0L
    while (true) {
      withFrameNanos { frameNanos ->
        val dt =
          if (lastNanos == 0L) {
            1f / 60f
          } else {
            ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
          }
        lastNanos = frameNanos

        val playing = latestPlaying
        val vol = latestVolume
        val tel = latestTelemetry

        val targetMorph = if (playing) 1f else 0f
        playMorph += (targetMorph - playMorph) * (1f - kotlin.math.exp(-dt * 4.2f))

        // Blend gentle time progression faster when active, calm drift when resting
        val speedScale = 0.42f + playMorph * (0.55f + smoothEnergy * 0.65f)
        phaseTime += dt * speedScale

        // Smooth audio telemetry at frame rate
        val targetEnergy = if (playing) tel.energy * (0.35f + vol * 0.65f) else 0f
        val targetSub = if (playing) tel.subEnergy * (0.35f + vol * 0.65f) else 0f
        val targetMid = if (playing) tel.midEnergy * (0.35f + vol * 0.65f) else 0f
        val targetAir = if (playing) tel.airEnergy * (0.35f + vol * 0.65f) else 0f

        val follow = 1f - kotlin.math.exp(-dt * 9.5f)
        smoothEnergy += (targetEnergy - smoothEnergy) * follow
        smoothSub += (targetSub - smoothSub) * (1f - kotlin.math.exp(-dt * 7.0f))
        smoothMid += (targetMid - smoothMid) * follow
        smoothAir += (targetAir - smoothAir) * (1f - kotlin.math.exp(-dt * 11.5f))

        subBaseline += (smoothSub - subBaseline) * (1f - kotlin.math.exp(-dt * 1.4f))

        // Interpolate live waveform samples smoothly
        val waveFollow = 1f - kotlin.math.exp(-dt * 14f)
        val rawWave = tel.waveSamples
        val n = min(smoothedWave.size, rawWave.size)
        for (i in 0 until n) {
          val targetSample = if (playing) rawWave[i] * (0.35f + vol * 0.65f) else 0f
          smoothedWave[i] += (targetSample - smoothedWave[i]) * waveFollow
        }

        // Spawn gentle acoustic swell ripples on real low-frequency swells in the brown noise
        pulseCooldown = (pulseCooldown - dt).coerceAtLeast(0f)
        val swellDelta = smoothSub - subBaseline
        if (playing && vol > 0.02f && pulseCooldown <= 0f && activePulses.size < 5) {
          if (swellDelta > 0.014f || (activePulses.isEmpty() && smoothEnergy > 0.04f)) {
            activePulses.add(
              AcousticPulse(
                progress = 0f,
                intensity = (0.35f + smoothSub * 0.85f).coerceIn(0.25f, 1f),
                speed = 0.22f + smoothEnergy * 0.14f,
              )
            )
            pulseCooldown = 0.72f
          }
        }

        // Advance and cull ripples
        val iter = activePulses.listIterator()
        while (iter.hasNext()) {
          val p = iter.next()
          p.progress += dt * p.speed
          if (p.progress >= 1f) {
            iter.remove()
          }
        }
      }
    }
  }

  val primary = MaterialTheme.colorScheme.primary
  val primaryContainer = MaterialTheme.colorScheme.primaryContainer
  val secondary = MaterialTheme.colorScheme.secondary
  val tertiary = MaterialTheme.colorScheme.tertiary
  val surfaceColor = MaterialTheme.colorScheme.surface
  val toggleDescription = stringResource(R.string.cd_visualizer_toggle)
  val interactionSource = remember { MutableInteractionSource() }

  Box(
    modifier =
      modifier
        .testTag("acoustic_visualizer")
        .semantics { contentDescription = toggleDescription }
        .clickable(
          interactionSource = interactionSource,
          indication = null,
          role = Role.Button,
          onClick = onTogglePlayback,
        ),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      when (style) {
        VisualizerStyle.RESONANCE ->
          drawResonanceBloom(
            phase = phaseTime,
            playMorph = playMorph,
            energy = smoothEnergy,
            sub = smoothSub,
            mid = smoothMid,
            air = smoothAir,
            wave = smoothedWave,
            pulses = activePulses,
            motes = motes,
            primary = primary,
            primaryContainer = primaryContainer,
            secondary = secondary,
            tertiary = tertiary,
            surfaceColor = surfaceColor,
          )
        VisualizerStyle.HORIZON ->
          drawHorizonAurora(
            phase = phaseTime,
            playMorph = playMorph,
            energy = smoothEnergy,
            sub = smoothSub,
            mid = smoothMid,
            wave = smoothedWave,
            motes = motes,
            primary = primary,
            secondary = secondary,
            tertiary = tertiary,
          )
        VisualizerStyle.RIPPLES ->
          drawZenRipples(
            phase = phaseTime,
            playMorph = playMorph,
            energy = smoothEnergy,
            sub = smoothSub,
            mid = smoothMid,
            air = smoothAir,
            pulses = activePulses,
            primary = primary,
            primaryContainer = primaryContainer,
            secondary = secondary,
            tertiary = tertiary,
          )
      }
    }
  }
}

private fun DrawScope.drawResonanceBloom(
  phase: Float,
  playMorph: Float,
  energy: Float,
  sub: Float,
  mid: Float,
  air: Float,
  wave: FloatArray,
  pulses: List<AcousticPulse>,
  motes: List<AmbientMote>,
  primary: Color,
  primaryContainer: Color,
  secondary: Color,
  tertiary: Color,
  surfaceColor: Color,
) {
  val center = Offset(size.width * 0.5f, size.height * 0.5f)
  val minDim = min(size.width, size.height)
  val baseRadius = minDim * (0.245f + playMorph * 0.045f + sub * 0.055f)

  // 1. Deep atmospheric radial glow breathing with sub-bass rumble
  val auraRadius = minDim * (0.48f + playMorph * 0.08f + sub * 0.12f)
  val auraAlpha = (0.14f + playMorph * 0.16f + energy * 0.16f).coerceIn(0f, 0.5f)
  drawCircle(
    brush =
      Brush.radialGradient(
        colorStops =
          arrayOf(
            0.0f to primary.copy(alpha = auraAlpha),
            0.42f to primaryContainer.copy(alpha = auraAlpha * 0.55f),
            0.78f to tertiary.copy(alpha = auraAlpha * 0.16f),
            1.0f to Color.Transparent,
          ),
        center = center,
        radius = auraRadius,
      ),
    radius = auraRadius,
    center = center,
  )

  // 2. Expanding audio-triggered swell ripples
  for (pulse in pulses) {
    val eased = 1f - (1f - pulse.progress) * (1f - pulse.progress)
    val r = baseRadius * (1.02f + eased * 1.15f)
    val fade = (1f - pulse.progress) * (1f - pulse.progress)
    val alpha = (fade * 0.34f * pulse.intensity * playMorph).coerceIn(0f, 0.45f)
    drawCircle(
      color = primary.copy(alpha = alpha),
      radius = r,
      center = center,
      style = Stroke(width = (2.4f - eased * 1.4f).dp.toPx()),
    )
  }

  // 3. Orbiting luminous acoustic motes reacting to audio flow
  for (mote in motes) {
    val angle = mote.baseAngle + phase * mote.orbitSpeed * (1f + energy * 1.2f)
    val radialDrift =
      sin(phase * 0.85f + mote.phase) * (minDim * 0.02f) + energy * minDim * 0.045f
    val r = minDim * mote.radiusRatio * (0.88f + playMorph * 0.14f) + radialDrift
    val pos = Offset(center.x + cos(angle) * r, center.y + sin(angle) * r)
    val twinkle = 0.5f + 0.5f * sin(phase * 1.6f + mote.phase)
    val moteAlpha = ((0.12f + playMorph * 0.32f + air * 0.25f) * twinkle).coerceIn(0f, 0.72f)
    val moteColor = if (mote.orbitSpeed > 0f) primary else tertiary
    drawCircle(
      color = moteColor.copy(alpha = moteAlpha),
      radius = mote.sizeDp.dp.toPx() * (0.85f + energy * 0.45f),
      center = pos,
    )
  }

  // 4. Three layered organic harmonic ribbon contours modulated by live waveform samples
  val layerSpecs =
    listOf(
      Triple(1.36f, tertiary.copy(alpha = 0.14f + playMorph * 0.11f), 0.72f),
      Triple(1.20f, secondary.copy(alpha = 0.20f + playMorph * 0.14f), -0.95f),
      Triple(1.06f, primary.copy(alpha = 0.28f + playMorph * 0.20f), 1.18f),
    )

  layerSpecs.forEachIndexed { layerIdx, (scaleFactor, fillColor, rotSpeed) ->
    val path =
      buildOrganicLoopPath(
        center = center,
        baseRadius = baseRadius * scaleFactor,
        phase = phase * rotSpeed + layerIdx * 1.35f,
        playMorph = playMorph,
        sub = sub,
        mid = mid,
        wave = wave,
        harmonicOffset = layerIdx + 3,
      )
    drawPath(path = path, color = fillColor)
    drawPath(
      path = path,
      color =
        if (layerIdx == 2) primary.copy(alpha = 0.42f + playMorph * 0.34f + air * 0.2f)
        else secondary.copy(alpha = 0.18f + playMorph * 0.20f),
      style = Stroke(width = (1.1f + layerIdx * 0.45f).dp.toPx()),
    )
  }

  // 5. Inner velvety luminous core orb
  val idleBreath = sin(phase * 1.35f) * 0.032f
  val coreRadius = baseRadius * (0.76f + idleBreath + sub * 0.10f)
  drawCircle(
    brush =
      Brush.radialGradient(
        colorStops =
          arrayOf(
            0.0f to primary.copy(alpha = 0.72f + playMorph * 0.24f),
            0.55f to primaryContainer.copy(alpha = 0.88f),
            0.88f to surfaceColor.copy(alpha = 0.72f),
            1.0f to primary.copy(alpha = 0.22f + playMorph * 0.22f),
          ),
        center = Offset(center.x - coreRadius * 0.16f, center.y - coreRadius * 0.18f),
        radius = coreRadius * 1.18f,
      ),
    radius = coreRadius,
    center = center,
  )

  // Crisp delicate specular rim around the core
  drawCircle(
    brush =
      Brush.sweepGradient(
        colors =
          listOf(
            primary.copy(alpha = 0.55f + playMorph * 0.35f),
            tertiary.copy(alpha = 0.22f + playMorph * 0.25f),
            secondary.copy(alpha = 0.15f),
            primary.copy(alpha = 0.55f + playMorph * 0.35f),
          ),
        center = center,
      ),
    radius = coreRadius,
    center = center,
    style = Stroke(width = 1.6.dp.toPx()),
  )
}

private fun buildOrganicLoopPath(
  center: Offset,
  baseRadius: Float,
  phase: Float,
  playMorph: Float,
  sub: Float,
  mid: Float,
  wave: FloatArray,
  harmonicOffset: Int,
): Path {
  val count = wave.size.coerceAtLeast(24)
  val points = Array(count) { Offset.Zero }
  val twoPi = (2.0 * PI).toFloat()

  for (i in 0 until count) {
    val t = i.toFloat() / count.toFloat()
    val angle = t * twoPi
    val harmonic1 = sin(angle * harmonicOffset + phase) * (0.045f + mid * 0.075f)
    val harmonic2 = cos(angle * (harmonicOffset + 2) - phase * 0.8f) * (0.025f + sub * 0.055f)
    val audioWave = wave[i % wave.size] * (0.095f * playMorph)
    val r = baseRadius * (1f + harmonic1 + harmonic2 + audioWave)
    points[i] = Offset(center.x + cos(angle) * r, center.y + sin(angle) * r)
  }

  val path = Path()
  val firstMid =
    Offset(
      (points[count - 1].x + points[0].x) * 0.5f,
      (points[count - 1].y + points[0].y) * 0.5f,
    )
  path.moveTo(firstMid.x, firstMid.y)
  for (i in 0 until count) {
    val curr = points[i]
    val next = points[(i + 1) % count]
    val midPt = Offset((curr.x + next.x) * 0.5f, (curr.y + next.y) * 0.5f)
    path.quadraticTo(curr.x, curr.y, midPt.x, midPt.y)
  }
  path.close()
  return path
}

private fun DrawScope.drawHorizonAurora(
  phase: Float,
  playMorph: Float,
  energy: Float,
  sub: Float,
  mid: Float,
  wave: FloatArray,
  motes: List<AmbientMote>,
  primary: Color,
  secondary: Color,
  tertiary: Color,
) {
  val w = size.width
  val h = size.height
  val midY = h * 0.52f

  // Soft ambient horizon glow
  drawCircle(
    brush =
      Brush.radialGradient(
        colors =
          listOf(
            primary.copy(alpha = 0.18f + playMorph * 0.16f + sub * 0.14f),
            Color.Transparent,
          ),
        center = Offset(w * 0.5f, midY),
        radius = w * 0.62f,
      ),
    radius = w * 0.62f,
    center = Offset(w * 0.5f, midY),
  )

  val ribbonConfigs =
    listOf(
      Triple(tertiary, 0.85f, -0.06f),
      Triple(secondary, 1.05f, -0.02f),
      Triple(primary, 1.25f, 0.02f),
      Triple(primary, 0.95f, 0.06f),
    )

  val segments = wave.size
  ribbonConfigs.forEachIndexed { idx, (color, speed, yOffsetFrac) ->
    val fillPath = Path()
    val strokePath = Path()
    val baselineY = midY + h * yOffsetFrac
    val ampScale = h * (0.045f + playMorph * 0.065f + (if (idx % 2 == 0) sub else mid) * 0.11f)

    var prevX = 0f
    var prevY = baselineY

    for (i in 0..segments) {
      val frac = i.toFloat() / segments.toFloat()
      val x = frac * w
      // Taper gently at screen edges so the wave feels suspended in space
      val window = sin(frac * PI.toFloat())
      val sample = wave[i % wave.size]
      val harmonic =
        sin(frac * 5.2f + phase * speed + idx * 1.1f) * 0.58f +
          cos(frac * 9.0f - phase * speed * 0.7f + idx) * 0.25f
      val y = baselineY - (harmonic * ampScale + sample * ampScale * 1.35f * playMorph) * window

      if (i == 0) {
        fillPath.moveTo(x, h)
        fillPath.lineTo(x, y)
        strokePath.moveTo(x, y)
      } else {
        val midX = (prevX + x) * 0.5f
        val midYCtrl = (prevY + y) * 0.5f
        fillPath.quadraticTo(prevX, prevY, midX, midYCtrl)
        strokePath.quadraticTo(prevX, prevY, midX, midYCtrl)
      }
      prevX = x
      prevY = y
    }
    fillPath.lineTo(w, prevY)
    fillPath.lineTo(w, h)
    fillPath.close()

    drawPath(
      path = fillPath,
      brush =
        Brush.verticalGradient(
          colors =
            listOf(
              color.copy(alpha = 0.22f + playMorph * 0.12f),
              color.copy(alpha = 0.04f),
              Color.Transparent,
            ),
          startY = baselineY - ampScale * 1.4f,
          endY = h * 0.94f,
        ),
    )
    drawPath(
      path = strokePath,
      color = color.copy(alpha = 0.36f + playMorph * 0.38f + energy * 0.18f),
      style = Stroke(width = (1.4f + idx * 0.3f).dp.toPx(), cap = StrokeCap.Round),
    )
  }

  // Drifting warm light particles above the horizon
  for (mote in motes.take(16)) {
    val xFrac = ((mote.baseAngle / (2f * PI.toFloat())) + phase * 0.015f) % 1f
    val x = xFrac * w
    val y =
      midY - h * 0.26f * mote.radiusRatio +
        sin(phase * 1.2f + mote.phase) * (14.dp.toPx() + energy * 18.dp.toPx())
    val alpha = (0.14f + playMorph * 0.35f) * (0.5f + 0.5f * sin(phase * 1.7f + mote.phase))
    drawCircle(
      color = primary.copy(alpha = alpha.coerceIn(0f, 0.65f)),
      radius = mote.sizeDp.dp.toPx(),
      center = Offset(x, y),
    )
  }
}

private fun DrawScope.drawZenRipples(
  phase: Float,
  playMorph: Float,
  energy: Float,
  sub: Float,
  mid: Float,
  air: Float,
  pulses: List<AcousticPulse>,
  primary: Color,
  primaryContainer: Color,
  secondary: Color,
  tertiary: Color,
) {
  val center = Offset(size.width * 0.5f, size.height * 0.5f)
  val maxRadius = min(size.width, size.height) * 0.44f

  // Soft ambient pool
  drawCircle(
    brush =
      Brush.radialGradient(
        colors =
          listOf(
            primaryContainer.copy(alpha = 0.45f + playMorph * 0.28f),
            primary.copy(alpha = 0.10f + sub * 0.16f),
            Color.Transparent,
          ),
        center = center,
        radius = maxRadius * 1.12f,
      ),
    radius = maxRadius * 1.12f,
    center = center,
  )

  // 7 continuous phase-flowing concentric acoustic rings
  val ringCount = 7
  for (i in 0 until ringCount) {
    val rawProgress = ((phase * 0.16f + i.toFloat() / ringCount) % 1f)
    val eased = rawProgress * rawProgress * (3f - 2f * rawProgress)
    val radius = maxRadius * (0.12f + eased * 0.88f) * (0.94f + sub * 0.12f)
    val edgeFade = sin(rawProgress * PI.toFloat())
    val ringAlpha = (edgeFade * (0.18f + playMorph * 0.44f + mid * 0.24f)).coerceIn(0f, 0.85f)
    val color =
      when (i % 3) {
        0 -> primary
        1 -> secondary
        else -> tertiary
      }
    val strokeWidth = (1.2f + (1f - rawProgress) * 2.2f + energy * 1.2f).dp.toPx()
    drawCircle(
      color = color.copy(alpha = ringAlpha),
      radius = radius,
      center = center,
      style = Stroke(width = strokeWidth),
    )
  }

  // Real-time sub-bass swell accents
  for (pulse in pulses) {
    val r = maxRadius * (0.16f + pulse.progress * 0.86f)
    val alpha = ((1f - pulse.progress) * 0.52f * pulse.intensity * playMorph).coerceIn(0f, 0.65f)
    drawCircle(
      color = primary.copy(alpha = alpha),
      radius = r,
      center = center,
      style = Stroke(width = (2.8f - pulse.progress * 1.8f).dp.toPx()),
    )
  }

  // Calm acoustic center droplet
  val coreR = maxRadius * (0.135f + sub * 0.045f + sin(phase * 1.5f) * 0.012f)
  drawCircle(
    brush =
      Brush.radialGradient(
        colors =
          listOf(
            primary.copy(alpha = 0.85f + air * 0.15f),
            primaryContainer.copy(alpha = 0.90f),
          ),
        center = center,
        radius = coreR,
      ),
    radius = coreR,
    center = center,
  )
}
