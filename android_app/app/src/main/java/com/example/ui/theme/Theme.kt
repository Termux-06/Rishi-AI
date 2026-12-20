package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.example.data.model.ThemePaletteOverride

val RishiShapes = Shapes(
  small = RoundedCornerShape(12.dp),
  medium = RoundedCornerShape(18.dp),
  large = RoundedCornerShape(24.dp),
  extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun RishiTheme(
  darkTheme: Boolean = false,
  paletteOverride: ThemePaletteOverride = ThemePaletteOverride(),
  content: @Composable () -> Unit
) {
  val lightScheme = lightColorScheme(
    primary = LogoIndigoPrimary,
    onPrimary = Color.White,
    primaryContainer = lerp(LogoIndigoPrimary, Color.White, 0.88f),
    onPrimaryContainer = InkPrimary,
    secondary = LogoPurpleSecondary,
    onSecondary = Color.White,
    secondaryContainer = lerp(LogoPurpleSecondary, Color.White, 0.89f),
    onSecondaryContainer = InkPrimary,
    tertiary = LogoCyanAccent,
    onTertiary = Color.White,
    tertiaryContainer = lerp(LogoCyanAccent, Color.White, 0.88f),
    onTertiaryContainer = InkPrimary,
    background = PorcelainBackground,
    onBackground = InkPrimary,
    surface = PureSurface,
    onSurface = InkPrimary,
    surfaceVariant = SoftTonalSurface,
    onSurfaceVariant = SlateSecondary,
    surfaceContainerLow = PureSurface,
    surfaceContainer = SoftTonalSurface,
    surfaceContainerHigh = SurfaceContainerHighest,
    outline = HairlineOutline,
    outlineVariant = HairlineOutline,
    error = ErrorCrimson,
    onError = Color.White,
    errorContainer = ErrorCrimsonBg,
    onErrorContainer = ErrorCrimson
  )

  val darkScheme = darkColorScheme(
    primary = DarkIndigoPrimary,
    onPrimary = ObsidianBackground,
    primaryContainer = lerp(LogoIndigoPrimary, ObsidianBackground, 0.72f),
    onPrimaryContainer = ObsidianInk,
    secondary = DarkPurpleSecondary,
    onSecondary = ObsidianBackground,
    secondaryContainer = lerp(LogoPurpleSecondary, ObsidianBackground, 0.72f),
    onSecondaryContainer = ObsidianInk,
    tertiary = DarkCyanAccent,
    onTertiary = ObsidianBackground,
    tertiaryContainer = lerp(LogoCyanAccent, ObsidianBackground, 0.72f),
    onTertiaryContainer = ObsidianInk,
    background = ObsidianBackground,
    onBackground = ObsidianInk,
    surface = ObsidianSurface,
    onSurface = ObsidianInk,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = ObsidianSlate,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceVariant,
    surfaceContainerHigh = ObsidianOutline,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutline,
    error = Color(0xFFF87171),
    onError = ObsidianBackground,
    errorContainer = Color(0xFF450A0A),
    onErrorContainer = Color(0xFFFECACA)
  )

  MaterialTheme(
    colorScheme = if (darkTheme) darkScheme else lightScheme,
    typography = RishiTypography,
    shapes = RishiShapes,
    content = content
  )
}
