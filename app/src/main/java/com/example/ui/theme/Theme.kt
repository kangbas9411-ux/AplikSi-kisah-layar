package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = EmeraldOnPrimary,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = EmeraldLight,
    secondary = AntiqueGold,
    onSecondary = AntiqueGoldDark,
    secondaryContainer = AntiqueGoldContainer,
    onSecondaryContainer = AntiqueGoldLight,
    tertiary = TerracottaAmber,
    onTertiary = TerracottaDark,
    tertiaryContainer = ParchmentSageContainer,
    onTertiaryContainer = IvoryText,
    background = ObsidianBg,
    onBackground = IvoryText,
    surface = ObsidianSurface,
    onSurface = IvoryText,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = MutedSandText,
    surfaceContainer = ObsidianSurface,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ObsidianSurfaceBright,
    outline = WarmOutline,
    error = ErrorCoral,
    errorContainer = ErrorContainerDark,
)

private val StudioLightColorScheme = lightColorScheme(
    primary = EmeraldLightPrimary,
    onPrimary = ParchmentBg,
    primaryContainer = EmeraldLightContainer,
    onPrimaryContainer = EmeraldOnPrimary,
    secondary = BrassPrimary,
    onSecondary = ParchmentBg,
    secondaryContainer = BrassContainer,
    onSecondaryContainer = AntiqueGoldDark,
    tertiary = TerracottaContainer,
    onTertiary = ParchmentBg,
    background = ParchmentBg,
    onBackground = EspressoInk,
    surface = ParchmentSurface,
    onSurface = EspressoInk,
    surfaceVariant = ParchmentSurfaceHigh,
    onSurfaceVariant = MutedUmber,
    outline = WarmOutline,
)

val StudioShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp),
)

@Composable
fun KisahLayarTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) StudioDarkColorScheme else StudioLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = KisahLayarTypography,
        shapes = StudioShapes,
        content = content,
    )
}
