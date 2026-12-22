package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.example.model.AppearanceSettings
import com.example.model.CalmPalette
import com.example.model.ThemeMode

fun resolveIsDarkTheme(themeMode: ThemeMode, systemDark: Boolean): Boolean =
  when (themeMode) {
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
    ThemeMode.SYSTEM -> systemDark
  }

@Composable
fun UmberTheme(
  appearance: AppearanceSettings = AppearanceSettings(),
  content: @Composable () -> Unit,
) {
  val isDark = resolveIsDarkTheme(appearance.themeMode, isSystemInDarkTheme())

  val colorScheme =
    when {
      appearance.useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }
      else -> {
        when (appearance.palette) {
          CalmPalette.UMBER -> if (isDark) UmberDarkScheme else UmberLightScheme
          CalmPalette.SLATE -> if (isDark) SlateDarkScheme else SlateLightScheme
          CalmPalette.SAGE -> if (isDark) SageDarkScheme else SageLightScheme
        }
      }
    }

  MaterialTheme(
    colorScheme = colorScheme,
    typography = Typography,
    content = content,
  )
}
