package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val FayroozDarkColorScheme = darkColorScheme(
    primary = CyanNeon,
    onPrimary = NavyDeep,
    primaryContainer = CyanDim,
    onPrimaryContainer = TextPrimary,
    secondary = SkyElectric,
    onSecondary = NavyDeep,
    secondaryContainer = NavySurfaceHigh,
    onSecondaryContainer = CyanBright,
    tertiary = StatusMint,
    onTertiary = NavyDeep,
    background = NavyDeep,
    onBackground = TextPrimary,
    surface = NavySurface,
    onSurface = TextPrimary,
    surfaceVariant = NavySurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = NavyBorder,
    outlineVariant = NavySurfaceHigh,
    error = StatusCoral,
    onError = NavyDeep
)

private val FayroozShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun FayroozTheme(
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = FayroozDarkColorScheme,
            typography = FayroozTypography,
            shapes = FayroozShapes,
            content = content
        )
    }
}
