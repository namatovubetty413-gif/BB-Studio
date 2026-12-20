package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val BbStudiosColorScheme =
  lightColorScheme(
    primary = InkBlack,
    onPrimary = PureWhite,
    secondary = TealButton,
    onSecondary = PureWhite,
    tertiary = MutedGreyText,
    onTertiary = PureWhite,
    background = PureWhite,
    onBackground = DeepCharcoal,
    surface = PureWhite,
    onSurface = DeepCharcoal,
    surfaceVariant = ChipSurface,
    onSurfaceVariant = MutedGreyText,
    outline = CardBorder,
    outlineVariant = DividerLight,
    error = ErrorRed,
    onError = PureWhite,
  )

@Composable
fun BBStudiosTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = BbStudiosColorScheme,
    typography = Typography,
    content = content,
  )
}
