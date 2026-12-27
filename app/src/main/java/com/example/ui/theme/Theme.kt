package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = ForestTeal,
    onPrimary = LimestoneSurface,
    primaryContainer = ForestTealContainer,
    onPrimaryContainer = OnForestTealContainer,
    secondary = Terracotta,
    onSecondary = LimestoneSurface,
    secondaryContainer = TerracottaContainer,
    onSecondaryContainer = OnTerracottaContainer,
    tertiary = WarmGold,
    onTertiary = InkPrimary,
    tertiaryContainer = WarmGoldContainer,
    onTertiaryContainer = OnWarmGoldContainer,
    background = LimestoneBg,
    onBackground = InkPrimary,
    surface = LimestoneSurface,
    onSurface = InkPrimary,
    surfaceVariant = LimestoneVariant,
    onSurfaceVariant = InkSecondary,
    outline = LimestoneOutline,
    outlineVariant = LimestoneOutlineVariant,
    error = ErrorCrimson,
    onError = LimestoneSurface
)

private val DarkColorScheme = darkColorScheme(
    primary = ForestTealDarkPrimary,
    onPrimary = ForestTealDarkOnPrimary,
    primaryContainer = ForestTealDarkContainer,
    onPrimaryContainer = ForestTealContainer,
    secondary = TerracottaDarkSecondary,
    onSecondary = TerracottaDarkOnSecondary,
    secondaryContainer = TerracottaDarkContainer,
    onSecondaryContainer = TerracottaContainer,
    tertiary = WarmGold,
    onTertiary = InkPrimary,
    tertiaryContainer = OnWarmGoldContainer,
    onTertiaryContainer = WarmGoldContainer,
    background = DarkBg,
    onBackground = DarkInkPrimary,
    surface = DarkSurface,
    onSurface = DarkInkPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkInkSecondary,
    outline = DarkOutline,
    outlineVariant = DarkSurfaceVariant,
    error = TerracottaLight,
    onError = InkPrimary
)

val PalaseShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PalaseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = PalaseShapes,
        content = content
    )
}
