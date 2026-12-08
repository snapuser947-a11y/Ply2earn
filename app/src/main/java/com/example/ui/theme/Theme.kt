package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val Play2EarnDarkColorScheme = darkColorScheme(
    primary = NeonPurple,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF2B1E5C),
    onPrimaryContainer = NeonPurpleBright,
    secondary = ElectricBlue,
    onSecondary = Color(0xFF04131F),
    secondaryContainer = Color(0xFF102A45),
    onSecondaryContainer = Color(0xFFBAE6FD),
    tertiary = NeonCyan,
    onTertiary = Color(0xFF04181D),
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = DeepSlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = ElevatedCardSurface,
    onSurfaceVariant = TextSecondary,
    outline = SurfaceBorder,
    error = CoralAlert,
    onError = Color.White
)

val Play2EarnShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun Play2EarnTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = Play2EarnDarkColorScheme,
        typography = Play2EarnTypography,
        shapes = Play2EarnShapes,
        content = content
    )
}
