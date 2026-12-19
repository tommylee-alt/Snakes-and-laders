package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val RoyalDarkScheme = darkColorScheme(
    primary = AmberGold,
    onPrimary = MidnightObsidian,
    primaryContainer = SlateElevated,
    onPrimaryContainer = WarmGoldBright,
    secondary = EmeraldMint,
    onSecondary = MidnightObsidian,
    secondaryContainer = Color(0xFF153A30),
    onSecondaryContainer = EmeraldMint,
    tertiary = ElectricCyan,
    onTertiary = MidnightObsidian,
    error = CoralCrimson,
    onError = IvoryText,
    background = MidnightObsidian,
    onBackground = IvoryText,
    surface = RoyalIndigo,
    onSurface = IvoryText,
    surfaceVariant = SlateSurface,
    onSurfaceVariant = MutedSlateText,
    outline = OutlineSubtle
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SnakesLaddersTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = RoyalDarkScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
