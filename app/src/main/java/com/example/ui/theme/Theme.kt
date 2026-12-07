package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val JarvisDarkColorScheme = darkColorScheme(
    primary = ArcCyan,
    onPrimary = ObsidianVoid,
    primaryContainer = Color(0xFF003642),
    onPrimaryContainer = Color(0xFFA6F4FF),
    secondary = AmberPulse,
    onSecondary = ObsidianVoid,
    secondaryContainer = AmberContainer,
    onSecondaryContainer = Color(0xFFFFDF99),
    tertiary = ArcBlue,
    onTertiary = Color.White,
    background = ObsidianVoid,
    onBackground = IceWhite,
    surface = DeepHudNavy,
    onSurface = IceWhite,
    surfaceVariant = ElevatedHudSlate,
    onSurfaceVariant = MistSlate,
    outline = HudBorderCyan,
    outlineVariant = Color(0xFF16273D),
    error = CrimsonAlert,
    onError = Color.White,
    errorContainer = CrimsonContainer,
    onErrorContainer = Color(0xFFFFDAD6)
)

private val JarvisLightColorScheme = lightColorScheme(
    primary = DeepTechTeal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB8EAFF),
    onPrimaryContainer = Color(0xFF001F28),
    secondary = Color(0xFF9C6500),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDEA6),
    onSecondaryContainer = Color(0xFF2D1600),
    tertiary = Color(0xFF1B5EBD),
    background = LightHudCanvas,
    onBackground = DeepTechInk,
    surface = LightHudSurface,
    onSurface = DeepTechInk,
    surfaceVariant = LightHudSurfaceVariant,
    onSurfaceVariant = Color(0xFF3E5266),
    outline = Color(0xFFB5C9DC),
    error = Color(0xFFBA1A1A),
    onError = Color.White
)

private val JarvisShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun JarvisTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) JarvisDarkColorScheme else JarvisLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = JarvisTypography,
        shapes = JarvisShapes,
        content = content
    )
}
