package com.example.ui.components

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppearanceSettings
import com.example.model.CalmPalette
import com.example.model.ThemeMode
import com.example.ui.theme.SagePreviewSwatch
import com.example.ui.theme.SlatePreviewSwatch
import com.example.ui.theme.UmberPreviewSwatch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceBottomSheet(
  appearance: AppearanceSettings,
  onSelectThemeMode: (ThemeMode) -> Unit,
  onToggleDynamicColor: (Boolean) -> Unit,
  onSelectPalette: (CalmPalette) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val dynamicColorSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 24.dp)
          .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
      Text(
        text = stringResource(R.string.theme_sheet_title),
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )

      // Theme Mode (Dark / Light / System)
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = stringResource(R.string.theme_mode_label),
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val modes =
          listOf(
            Triple(ThemeMode.DARK, R.string.theme_mode_dark, Icons.Outlined.DarkMode),
            Triple(ThemeMode.LIGHT, R.string.theme_mode_light, Icons.Outlined.LightMode),
            Triple(ThemeMode.SYSTEM, R.string.theme_mode_system, Icons.Outlined.Smartphone),
          )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          modes.forEachIndexed { index, (mode, labelRes, icon) ->
            SegmentedButton(
              selected = appearance.themeMode == mode,
              onClick = { onSelectThemeMode(mode) },
              shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
              modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}"),
              icon = {
                Icon(
                  imageVector = icon,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
              },
            ) {
              Text(text = stringResource(labelRes), style = MaterialTheme.typography.labelLarge)
            }
          }
        }
      }

      // Android Theme Color (Material You Dynamic Color) Toggle
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
      ) {
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clickable(enabled = dynamicColorSupported) {
                onToggleDynamicColor(!appearance.useDynamicColor)
              }
              .padding(horizontal = 16.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Box(
            modifier =
              Modifier.size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.AutoAwesome,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.size(20.dp),
            )
          }

          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = stringResource(R.string.dynamic_color_title),
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text =
                stringResource(
                  if (dynamicColorSupported) R.string.dynamic_color_subtitle_supported
                  else R.string.dynamic_color_subtitle_unsupported
                ),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          Switch(
            checked = dynamicColorSupported && appearance.useDynamicColor,
            onCheckedChange = { if (dynamicColorSupported) onToggleDynamicColor(it) },
            enabled = dynamicColorSupported,
            modifier = Modifier.testTag("dynamic_color_switch"),
          )
        }
      }

      // Curated Calm Palettes (active when Android Dynamic Color is disabled or unsupported)
      val palettesEnabled = !dynamicColorSupported || !appearance.useDynamicColor
      Column(
        modifier = Modifier.alpha(if (palettesEnabled) 1f else 0.45f),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = stringResource(R.string.palette_section_label),
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          PaletteChoiceCard(
            label = stringResource(R.string.palette_umber),
            swatch = UmberPreviewSwatch,
            selected = palettesEnabled && appearance.palette == CalmPalette.UMBER,
            onClick = {
              if (appearance.useDynamicColor) onToggleDynamicColor(false)
              onSelectPalette(CalmPalette.UMBER)
            },
            modifier = Modifier.weight(1f).testTag("palette_umber"),
          )
          PaletteChoiceCard(
            label = stringResource(R.string.palette_slate),
            swatch = SlatePreviewSwatch,
            selected = palettesEnabled && appearance.palette == CalmPalette.SLATE,
            onClick = {
              if (appearance.useDynamicColor) onToggleDynamicColor(false)
              onSelectPalette(CalmPalette.SLATE)
            },
            modifier = Modifier.weight(1f).testTag("palette_slate"),
          )
          PaletteChoiceCard(
            label = stringResource(R.string.palette_sage),
            swatch = SagePreviewSwatch,
            selected = palettesEnabled && appearance.palette == CalmPalette.SAGE,
            onClick = {
              if (appearance.useDynamicColor) onToggleDynamicColor(false)
              onSelectPalette(CalmPalette.SAGE)
            },
            modifier = Modifier.weight(1f).testTag("palette_sage"),
          )
        }
      }
    }
  }
}

@Composable
private fun PaletteChoiceCard(
  label: String,
  swatch: Color,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onClick,
    modifier = modifier.height(64.dp),
    shape = RoundedCornerShape(18.dp),
    color =
      if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
      else MaterialTheme.colorScheme.surfaceContainer,
    border =
      BorderStroke(
        width = if (selected) 1.5.dp else 1.dp,
        color =
          if (selected) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
      ),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      Box(
        modifier =
          Modifier.size(22.dp)
            .clip(CircleShape)
            .background(swatch)
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f), CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        if (selected) {
          Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = null,
            tint = Color(0xFF14100E),
            modifier = Modifier.size(14.dp),
          )
        }
      }
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerBottomSheet(
  selectedMinutes: Int?,
  onSelectTimer: (Int?) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val options = listOf<Int?>(null, 15, 30, 45, 60, 120)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 24.dp)
          .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = stringResource(R.string.timer_title),
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = stringResource(R.string.timer_subtitle),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        options.chunked(3).forEach { rowItems ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            rowItems.forEach { minutes ->
              val isSelected = selectedMinutes == minutes
              val label =
                when (minutes) {
                  null -> stringResource(R.string.timer_continuous)
                  60 -> stringResource(R.string.timer_hour)
                  120 -> stringResource(R.string.timer_hours, 2)
                  else -> stringResource(R.string.timer_minutes, minutes)
                }
              Surface(
                onClick = {
                  onSelectTimer(minutes)
                  onDismiss()
                },
                modifier =
                  Modifier.weight(1f)
                    .height(52.dp)
                    .testTag("timer_option_${minutes ?: "continuous"}"),
                shape = RoundedCornerShape(16.dp),
                color =
                  if (isSelected) MaterialTheme.colorScheme.primaryContainer
                  else MaterialTheme.colorScheme.surfaceContainer,
                border =
                  BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color =
                      if (isSelected) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                  ),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color =
                      if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                      else MaterialTheme.colorScheme.onSurface,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}
