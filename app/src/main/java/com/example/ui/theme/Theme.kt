package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val WinPayDarkColorScheme =
  darkColorScheme(
    primary = EmeraldMint,
    onPrimary = MidnightNavy,
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = EmeraldMint,
    secondary = ChampagneGold,
    onSecondary = MidnightNavy,
    secondaryContainer = GoldContainerDark,
    onSecondaryContainer = ChampagneGold,
    tertiary = SkyInfo,
    onTertiary = MidnightNavy,
    background = MidnightNavy,
    onBackground = PureWhite,
    surface = DeepSlate,
    onSurface = PureWhite,
    surfaceVariant = CardNavy,
    onSurfaceVariant = LightMutedText,
    surfaceContainerLowest = MidnightNavy,
    surfaceContainerLow = DeepSlate,
    surfaceContainer = CardNavy,
    surfaceContainerHigh = ElevatedNavy,
    outline = Color(0xFF2D3E68),
    outlineVariant = Color(0xFF1F2D4F),
    error = CrimsonError,
    onError = PureWhite,
    errorContainer = CrimsonContainerDark,
    onErrorContainer = Color(0xFFFCA5A5),
  )

private val WinPayLightColorScheme =
  lightColorScheme(
    primary = EmeraldDeep,
    onPrimary = PureWhite,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = Color(0xFF065F46),
    secondary = GoldDeep,
    onSecondary = PureWhite,
    secondaryContainer = GoldContainerLight,
    onSecondaryContainer = Color(0xFF78350F),
    tertiary = Color(0xFF0284C7),
    onTertiary = PureWhite,
    background = CrispOffWhite,
    onBackground = DarkInk,
    surface = PureWhite,
    onSurface = DarkInk,
    surfaceVariant = SoftSlateSurface,
    onSurfaceVariant = MutedSlate,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = CrispOffWhite,
    surfaceContainer = SoftSlateSurface,
    surfaceContainerHigh = Color(0xFFDCE4F0),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0),
    error = CrimsonError,
    onError = PureWhite,
    errorContainer = CrimsonContainerLight,
    onErrorContainer = Color(0xFF991B1B),
  )

val WinPayShapes =
  Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
  )

@Composable
fun WinPayTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) WinPayDarkColorScheme else WinPayLightColorScheme
  MaterialTheme(
    colorScheme = colorScheme,
    typography = WinPayTypography,
    shapes = WinPayShapes,
    content = content,
  )
}
