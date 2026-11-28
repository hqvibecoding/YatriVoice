package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val YatriDarkColorScheme = darkColorScheme(
    primary = DarkTealAccent,
    onPrimary = Color(0xFF042F2E),
    primaryContainer = DarkTealContainer,
    onPrimaryContainer = Color(0xFF99F6E4),
    secondary = DarkAmberStatus,
    onSecondary = Color(0xFF2E1000),
    secondaryContainer = DarkAmberContainer,
    onSecondaryContainer = Color(0xFFFDE68A),
    tertiary = SemanticSuccess,
    onTertiary = Color(0xFF022C22),
    background = DarkBackground,
    onBackground = DarkTextMain,
    surface = DarkCard,
    onSurface = DarkTextMain,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkOutline,
    error = SemanticError,
    onError = Color.White,
    errorContainer = SemanticErrorContainer,
    onErrorContainer = Color(0xFFFECACA),
)

private val YatriLightColorScheme = lightColorScheme(
    primary = LightTealAccent,
    onPrimary = Color.White,
    primaryContainer = LightTealContainer,
    onPrimaryContainer = Color(0xFF115E59),
    secondary = LightAmberStatus,
    onSecondary = Color.White,
    secondaryContainer = LightAmberContainer,
    onSecondaryContainer = Color(0xFF78350F),
    tertiary = SemanticSuccess,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightTextMain,
    surface = LightCard,
    onSurface = LightTextMain,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = LightOutline,
    error = SemanticError,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF991B1B),
)

val YatriShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun YatriVoiceTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) YatriDarkColorScheme else YatriLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = YatriTypography,
        shapes = YatriShapes,
        content = content
    )
}
