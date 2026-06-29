package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme =
  darkColorScheme(
    primary = MumbaiPrimaryDark,
    secondary = MumbaiSecondaryDark,
    tertiary = MumbaiTertiaryDark,
    background = MumbaiBackgroundDark,
    surface = MumbaiSurfaceDark,
    onPrimary = Color(0xFF0E1621),
    onSecondary = Color(0xFF0E1621),
    onBackground = Color(0xFFE2E8F0),
    onSurface = Color(0xFFF1F5F9)
  )

private val LightColorScheme =
  lightColorScheme(
    primary = MumbaiPrimary,
    secondary = MumbaiSecondary,
    tertiary = MumbaiTertiary,
    background = MumbaiBackground,
    surface = MumbaiSurface,
    onPrimary = Color.White,
    onSecondary = Color(0xFF1A1A1A), // Clean near black primary text overlay
    onBackground = Color(0xFF1A1A1A), // Sleek primary text
    onSurface = Color(0xFF1A1A1A)     // Sleek primary text
  )

@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  dynamicColor: Boolean = false, // Set to false to preserve our gorgeous custom Mumbai theme branding
  content: @Composable () -> Unit,
) {
  val colorScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }

      darkTheme -> DarkColorScheme
      else -> LightColorScheme
    }

  MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
