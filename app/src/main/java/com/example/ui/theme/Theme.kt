package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val LosSantoshDarkScheme = darkColorScheme(
    primary = SunsetGold,
    onPrimary = ObsidianNight,
    primaryContainer = CarbonPanel,
    onPrimaryContainer = NeonAmber,
    secondary = PalmEmerald,
    onSecondary = ObsidianNight,
    secondaryContainer = SlateSurface,
    onSecondaryContainer = PureWhite,
    tertiary = SunsetCoral,
    onTertiary = PureWhite,
    background = ObsidianNight,
    onBackground = PureWhite,
    surface = MidnightAsphalt,
    onSurface = PureWhite,
    surfaceVariant = CarbonPanel,
    onSurfaceVariant = MutedSilver,
    outline = GlassBorder,
    error = PoliceRed,
    onError = PureWhite
)

@Composable
fun LosSantoshTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = LosSantoshDarkScheme,
        typography = Typography,
        content = content
    )
}
