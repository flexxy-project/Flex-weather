package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class LiquidGlassPalette(
  val isDark: Boolean,
  val isFrost: Boolean,
  val bgTop: Color,
  val bgBottom: Color,
  val textPrimary: Color,
  val textSecondary: Color,
  val accent: Color,
  val glassTop: Color,
  val glassMid: Color,
  val glassBottom: Color,
  val glassBorder: Color,
  val glassOuterBorder: Color,
  val glassHighlight: Color,
  val chipBg: Color,
  val blobPrimary: Color,
  val blobSecondary: Color,
  val divider: Color,
)

private val LightPalette =
  LiquidGlassPalette(
    isDark = false,
    isFrost = false,
    bgTop = LightBgTop,
    bgBottom = LightBgBottom,
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    accent = LightAccent,
    glassTop = LightGlassTop,
    glassMid = LightGlassMid,
    glassBottom = LightGlassBottom,
    glassBorder = LightGlassBorder,
    glassOuterBorder = LightGlassOuterBorder,
    glassHighlight = Color(0x88FFFFFF),
    chipBg = LightChipBg,
    blobPrimary = LightBlobPrimary,
    blobSecondary = LightBlobSecondary,
    divider = Color(0x3D5B7BA8),
  )

private val DarkPalette =
  LiquidGlassPalette(
    isDark = true,
    isFrost = false,
    bgTop = DarkBgTop,
    bgBottom = DarkBgBottom,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    accent = DarkAccent,
    glassTop = DarkGlassTop,
    glassMid = DarkGlassMid,
    glassBottom = DarkGlassBottom,
    glassBorder = DarkGlassBorder,
    glassOuterBorder = DarkGlassOuterBorder,
    glassHighlight = Color(0x2EFFFFFF),
    chipBg = DarkChipBg,
    blobPrimary = DarkBlobPrimary,
    blobSecondary = DarkBlobSecondary,
    divider = Color(0x387D96BE),
  )

val LocalLiquidPalette = staticCompositionLocalOf { LightPalette }

private val DarkColorScheme =
  darkColorScheme(
    primary = DarkAccent,
    onPrimary = Color.White,
    background = DarkBgTop,
    onBackground = DarkTextPrimary,
    surface = Color(0xFF101828),
    onSurface = DarkTextPrimary,
    surfaceVariant = Color(0xFF1A253A),
    onSurfaceVariant = DarkTextSecondary,
  )

private val LightColorScheme =
  lightColorScheme(
    primary = LightAccent,
    onPrimary = Color.White,
    background = LightBgTop,
    onBackground = LightTextPrimary,
    surface = Color(0xFFEAF2FC),
    onSurface = LightTextPrimary,
    surfaceVariant = Color(0xFFD9E6F7),
    onSurfaceVariant = LightTextSecondary,
  )

@Composable
fun WeatherGlassTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  isFrost: Boolean = false,
  content: @Composable () -> Unit,
) {
  val basePalette = if (darkTheme) DarkPalette else LightPalette
  val palette =
    if (isFrost) {
      basePalette.copy(
        isFrost = true,
        glassTop =
          if (darkTheme) Color(0x3E234068) else Color(0x9EE9F5FF),
        glassMid =
          if (darkTheme) Color(0x2B172C4A) else Color(0x78D8ECFF),
        glassBottom =
          if (darkTheme) Color(0x38284B78) else Color(0x68C0DDFB),
        glassBorder =
          if (darkTheme) Color(0x72C4E6FF) else Color(0xF5FFFFFF),
        glassOuterBorder =
          if (darkTheme) Color(0x78040B16) else Color(0x66497AB8),
      )
    } else {
      basePalette
    }

  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

  CompositionLocalProvider(LocalLiquidPalette provides palette) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = AppTypography,
    ) {
      ProvideTextStyle(value = AppTypography.bodyLarge, content = content)
    }
  }
}
