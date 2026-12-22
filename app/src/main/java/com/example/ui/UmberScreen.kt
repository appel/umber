package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.AudioTelemetry
import com.example.model.NoiseTone
import com.example.model.PlaybackState
import com.example.model.VisualizerStyle
import com.example.ui.components.AcousticVisualizer
import com.example.ui.components.AppearanceBottomSheet
import com.example.ui.components.SleepTimerBottomSheet
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun UmberScreen(
  viewModel: MainViewModel,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()

  var showAppearanceSheet by rememberSaveable { mutableStateOf(false) }
  var showTimerSheet by rememberSaveable { mutableStateOf(false) }
  var askedNotificationPermission by rememberSaveable { mutableStateOf(false) }

  val context = LocalContext.current
  val haptic = LocalHapticFeedback.current

  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      // Playback proceeds smoothly whether notification permission is granted or declined
    }

  val handleTogglePlayback = {
    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    val willPlay = !uiState.playback.isPlaying
    if (
      willPlay &&
        !askedNotificationPermission &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    ) {
      val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      if (!granted) {
        askedNotificationPermission = true
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    }
    viewModel.togglePlayback()
  }

  val ambientGlowAlpha by
    animateFloatAsState(
      targetValue = if (uiState.playback.isPlaying) 0.19f else 0.08f,
      animationSpec = tween(durationMillis = 700),
      label = "ambientGlowAlpha",
    )
  val primaryGlow = MaterialTheme.colorScheme.primary
  val tertiaryGlow = MaterialTheme.colorScheme.tertiary
  val backgroundBase = MaterialTheme.colorScheme.background

  Scaffold(
    modifier =
      modifier.fillMaxSize().drawBehind {
        drawRect(color = backgroundBase)
        drawCircle(
          brush =
            Brush.radialGradient(
              colors = listOf(primaryGlow.copy(alpha = ambientGlowAlpha), Color.Transparent),
              center = Offset(size.width * 0.5f, size.height * 0.36f),
              radius = size.maxDimension * 0.62f,
            ),
          radius = size.maxDimension * 0.62f,
          center = Offset(size.width * 0.5f, size.height * 0.36f),
        )
        drawCircle(
          brush =
            Brush.radialGradient(
              colors =
                listOf(tertiaryGlow.copy(alpha = ambientGlowAlpha * 0.45f), Color.Transparent),
              center = Offset(size.width * 0.85f, size.height * 0.85f),
              radius = size.maxDimension * 0.48f,
            ),
          radius = size.maxDimension * 0.48f,
          center = Offset(size.width * 0.85f, size.height * 0.85f),
        )
      },
    containerColor = Color.Transparent,
    contentWindowInsets = WindowInsets.safeDrawing,
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 20.dp)
    ) {
      val isWideLayout = maxWidth >= 640.dp && maxWidth > maxHeight

      Column(modifier = Modifier.fillMaxSize()) {
        TopSanctuaryBar(
          playback = uiState.playback,
          onOpenTimer = { showTimerSheet = true },
          onOpenTheme = { showAppearanceSheet = true },
        )

        if (isWideLayout) {
          Row(
            modifier = Modifier.fillMaxSize().padding(bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(24.dp),
          ) {
            Column(
              modifier = Modifier.weight(1.1f).fillMaxHeight(),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center,
            ) {
              AcousticVisualizer(
                isPlaying = uiState.playback.isPlaying,
                effectiveVolume = uiState.playback.effectiveVolume,
                telemetry = telemetry,
                style = uiState.appearance.visualizerStyle,
                onTogglePlayback = handleTogglePlayback,
                modifier = Modifier.weight(1f).fillMaxWidth(),
              )
              VisualizerStyleStrip(
                selected = uiState.appearance.visualizerStyle,
                onSelect = viewModel::setVisualizerStyle,
                modifier = Modifier.padding(top = 8.dp),
              )
            }

            Box(
              modifier = Modifier.weight(1f).fillMaxHeight(),
              contentAlignment = Alignment.Center,
            ) {
              ControlDeckCard(
                playback = uiState.playback,
                onTogglePlayback = handleTogglePlayback,
                onVolumeChange = viewModel::setVolume,
                onVolumeChangeFinished = { viewModel.persistVolume(uiState.playback.volume) },
                onToggleMute = {
                  haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  viewModel.toggleMute()
                },
                onSelectTone = { tone ->
                  haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  viewModel.setTone(tone)
                },
                modifier = Modifier.fillMaxWidth().widthIn(max = 440.dp),
              )
            }
          }
        } else {
          Column(
            modifier = Modifier.fillMaxSize().padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            // Centerpiece Live Audio-Synced Visualizer
            AcousticVisualizer(
              isPlaying = uiState.playback.isPlaying,
              effectiveVolume = uiState.playback.effectiveVolume,
              telemetry = telemetry,
              style = uiState.appearance.visualizerStyle,
              onTogglePlayback = handleTogglePlayback,
              modifier = Modifier.weight(1f).fillMaxWidth(),
            )

            // Subtle Visualizer Mode Pills
            VisualizerStyleStrip(
              selected = uiState.appearance.visualizerStyle,
              onSelect = { style ->
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                viewModel.setVisualizerStyle(style)
              },
              modifier = Modifier.padding(bottom = 16.dp),
            )

            // Clean Control Deck (Volume Slider + Tone + Play/Pause)
            ControlDeckCard(
              playback = uiState.playback,
              onTogglePlayback = handleTogglePlayback,
              onVolumeChange = viewModel::setVolume,
              onVolumeChangeFinished = { viewModel.persistVolume(uiState.playback.volume) },
              onToggleMute = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                viewModel.toggleMute()
              },
              onSelectTone = { tone ->
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                viewModel.setTone(tone)
              },
              modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
            )
          }
        }
      }
    }
  }

  if (showAppearanceSheet) {
    AppearanceBottomSheet(
      appearance = uiState.appearance,
      onSelectThemeMode = viewModel::setThemeMode,
      onToggleDynamicColor = viewModel::setUseDynamicColor,
      onSelectPalette = viewModel::setPalette,
      onDismiss = { showAppearanceSheet = false },
    )
  }

  if (showTimerSheet) {
    SleepTimerBottomSheet(
      selectedMinutes = uiState.playback.sleepTimerDurationMinutes,
      onSelectTimer = viewModel::setSleepTimer,
      onDismiss = { showTimerSheet = false },
    )
  }
}

@Composable
private fun TopSanctuaryBar(
  playback: PlaybackState,
  onOpenTimer: () -> Unit,
  onOpenTheme: () -> Unit,
) {
  val dotColor by
    animateColorAsState(
      targetValue =
        if (playback.isPlaying) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
      animationSpec = tween(400),
      label = "statusDotColor",
    )

  val timerRemaining = playback.sleepTimerRemainingSeconds
  val statusText =
    when {
      playback.isPlaying && timerRemaining != null && timerRemaining > 0 ->
        stringResource(R.string.status_timer_remaining, formatCountdown(timerRemaining))
      playback.isPlaying -> stringResource(R.string.status_playing)
      else -> stringResource(R.string.status_paused)
    }

  Row(
    modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = stringResource(R.string.app_name),
          style = MaterialTheme.typography.headlineMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
          text = stringResource(R.string.app_subtitle),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
          modifier = Modifier.padding(top = 4.dp),
        )
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(dotColor))
        Text(
          text = statusText,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.testTag("playback_status_text"),
        )
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      val timerActive = playback.sleepTimerDurationMinutes != null
      FilledTonalIconButton(
        onClick = onOpenTimer,
        modifier = Modifier.size(48.dp).testTag("sleep_timer_button"),
        colors =
          IconButtonDefaults.filledTonalIconButtonColors(
            containerColor =
              if (timerActive) MaterialTheme.colorScheme.primaryContainer
              else MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor =
              if (timerActive) MaterialTheme.colorScheme.onPrimaryContainer
              else MaterialTheme.colorScheme.onSurfaceVariant,
          ),
      ) {
        Icon(
          imageVector = if (timerActive) Icons.Rounded.Bedtime else Icons.Outlined.Bedtime,
          contentDescription = stringResource(R.string.cd_sleep_timer),
        )
      }

      FilledTonalIconButton(
        onClick = onOpenTheme,
        modifier = Modifier.size(48.dp).testTag("theme_settings_button"),
        colors =
          IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
          ),
      ) {
        Icon(
          imageVector = Icons.Outlined.Palette,
          contentDescription = stringResource(R.string.cd_open_theme_settings),
        )
      }
    }
  }
}

@Composable
private fun VisualizerStyleStrip(
  selected: VisualizerStyle,
  onSelect: (VisualizerStyle) -> Unit,
  modifier: Modifier = Modifier,
) {
  val items =
    listOf(
      VisualizerStyle.RESONANCE to R.string.visualizer_orb,
      VisualizerStyle.HORIZON to R.string.visualizer_horizon,
      VisualizerStyle.RIPPLES to R.string.visualizer_ripples,
    )

  Surface(
    modifier = modifier,
    shape = CircleShape,
    color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.85f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
  ) {
    Row(
      modifier = Modifier.padding(4.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      items.forEach { (style, labelRes) ->
        val isSelected = selected == style
        val bgColor by
          animateColorAsState(
            targetValue =
              if (isSelected) MaterialTheme.colorScheme.secondaryContainer
              else Color.Transparent,
            animationSpec = tween(220),
            label = "visualizerPillBg",
          )
        val textColor by
          animateColorAsState(
            targetValue =
              if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer
              else MaterialTheme.colorScheme.onSurfaceVariant,
            animationSpec = tween(220),
            label = "visualizerPillText",
          )
        Box(
          modifier =
            Modifier.clip(CircleShape)
              .background(bgColor)
              .clickable { onSelect(style) }
              .testTag("visualizer_style_${style.name.lowercase()}")
              .padding(horizontal = 14.dp, vertical = 8.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelMedium,
            color = textColor,
          )
        }
      }
    }
  }
}

@Composable
private fun ControlDeckCard(
  playback: PlaybackState,
  onTogglePlayback: () -> Unit,
  onVolumeChange: (Float) -> Unit,
  onVolumeChangeFinished: () -> Unit,
  onToggleMute: () -> Unit,
  onSelectTone: (NoiseTone) -> Unit,
  modifier: Modifier = Modifier,
) {
  val volumePercent = (playback.effectiveVolume * 100f).roundToInt()
  val volumeIcon =
    when {
      playback.isMuted || playback.volume <= 0.005f -> Icons.AutoMirrored.Rounded.VolumeOff
      playback.volume < 0.45f -> Icons.AutoMirrored.Rounded.VolumeDown
      else -> Icons.AutoMirrored.Rounded.VolumeUp
    }
  val sliderDescription = stringResource(R.string.cd_volume_slider)

  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(30.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.92f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
    tonalElevation = 2.dp,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp),
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      // Clean Volume Slider Section
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
              onClick = onToggleMute,
              modifier = Modifier.size(48.dp).testTag("mute_toggle_button"),
            ) {
              Icon(
                imageVector = volumeIcon,
                contentDescription = stringResource(R.string.cd_mute_toggle),
                tint =
                  if (playback.isMuted) MaterialTheme.colorScheme.outline
                  else MaterialTheme.colorScheme.primary,
              )
            }
            Text(
              text = stringResource(R.string.volume_label),
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          Text(
            text =
              if (playback.isMuted || playback.volume <= 0.005f) {
                stringResource(R.string.volume_muted)
              } else {
                stringResource(R.string.volume_percent, volumePercent)
              },
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(end = 8.dp).testTag("volume_percentage_text"),
          )
        }

        Slider(
          value = playback.effectiveVolume,
          onValueChange = onVolumeChange,
          onValueChangeFinished = onVolumeChangeFinished,
          valueRange = 0f..1f,
          modifier =
            Modifier.fillMaxWidth()
              .padding(horizontal = 6.dp)
              .testTag("volume_slider")
              .semantics { contentDescription = sliderDescription },
          colors =
            SliderDefaults.colors(
              thumbColor = MaterialTheme.colorScheme.primary,
              activeTrackColor = MaterialTheme.colorScheme.primary,
              inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            ),
        )
      }

      // Tone Character & Play/Pause Action Row
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        ToneSelectorRow(
          selectedTone = playback.tone,
          onSelectTone = onSelectTone,
          modifier = Modifier.weight(1f),
        )

        Spacer(modifier = Modifier.width(14.dp))

        PlayPauseOrbButton(
          isPlaying = playback.isPlaying,
          onClick = onTogglePlayback,
        )
      }
    }
  }
}

@Composable
private fun ToneSelectorRow(
  selectedTone: NoiseTone,
  onSelectTone: (NoiseTone) -> Unit,
  modifier: Modifier = Modifier,
) {
  val tones =
    listOf(
      NoiseTone.DEEP to R.string.tone_deep,
      NoiseTone.WARM to R.string.tone_warm,
      NoiseTone.VELVET to R.string.tone_velvet,
    )

  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
  ) {
    Row(
      modifier = Modifier.padding(4.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      tones.forEach { (tone, labelRes) ->
        val isSelected = selectedTone == tone
        val bg by
          animateColorAsState(
            targetValue =
              if (isSelected) MaterialTheme.colorScheme.primaryContainer
              else Color.Transparent,
            animationSpec = tween(220),
            label = "tonePillBg",
          )
        val fg by
          animateColorAsState(
            targetValue =
              if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
              else MaterialTheme.colorScheme.onSurfaceVariant,
            animationSpec = tween(220),
            label = "tonePillFg",
          )

        Box(
          modifier =
            Modifier.weight(1f)
              .height(48.dp)
              .clip(RoundedCornerShape(16.dp))
              .background(bg)
              .clickable { onSelectTone(tone) }
              .testTag("tone_${tone.name.lowercase()}"),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelLarge,
            color = fg,
          )
        }
      }
    }
  }
}

@Composable
private fun PlayPauseOrbButton(
  isPlaying: Boolean,
  onClick: () -> Unit,
) {
  val cornerRadius by
    animateDpAsState(
      targetValue = if (isPlaying) 20.dp else 32.dp,
      animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
      label = "playCorner",
    )
  val containerColor by
    animateColorAsState(
      targetValue =
        if (isPlaying) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.primaryContainer,
      animationSpec = tween(280),
      label = "playContainer",
    )
  val contentColor by
    animateColorAsState(
      targetValue =
        if (isPlaying) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onPrimaryContainer,
      animationSpec = tween(280),
      label = "playContent",
    )

  Surface(
    onClick = onClick,
    modifier = Modifier.size(64.dp).testTag("play_pause_button"),
    shape = RoundedCornerShape(cornerRadius),
    color = containerColor,
    contentColor = contentColor,
    shadowElevation = if (isPlaying) 6.dp else 2.dp,
  ) {
    Box(contentAlignment = Alignment.Center) {
      AnimatedContent(
        targetState = isPlaying,
        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(180)) },
        label = "playPauseIcon",
      ) { playing ->
        Icon(
          imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
          contentDescription =
            stringResource(
              if (playing) R.string.cd_pause_brown_noise else R.string.cd_play_brown_noise
            ),
          modifier = Modifier.size(32.dp),
        )
      }
    }
  }
}

private fun formatCountdown(totalSeconds: Int): String {
  val hours = totalSeconds / 3600
  val minutes = (totalSeconds % 3600) / 60
  val seconds = totalSeconds % 60
  return if (hours > 0) {
    String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
  } else {
    String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
  }
}
