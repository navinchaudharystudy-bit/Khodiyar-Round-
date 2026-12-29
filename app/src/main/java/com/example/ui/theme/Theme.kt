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

private val ForestLightColorScheme = lightColorScheme(
    primary = OfficialDeepForestGreen,
    onPrimary = Color.White,
    primaryContainer = ForestSageTint,
    onPrimaryContainer = OfficialDeepForestGreen,
    secondary = OfficialNaturalGreen,
    onSecondary = Color.White,
    secondaryContainer = EarthSandContainer,
    onSecondaryContainer = OfficialCharcoalGreen,
    tertiary = OfficialNaturalGold,
    onTertiary = OfficialDeepForestGreen,
    tertiaryContainer = OfficialWarmIvory,
    onTertiaryContainer = OfficialCharcoalGreen,
    background = OfficialWarmCream,
    onBackground = OfficialCharcoalGreen,
    surface = FieldSurfaceWhite,
    onSurface = OfficialCharcoalGreen,
    surfaceVariant = FieldSurfaceVariant,
    onSurfaceVariant = FieldTextMuted,
    outline = FieldOutline,
    error = OfficialEmergencyRed,
    onError = Color.White,
    errorContainer = SosEmergencyContainer,
    onErrorContainer = Color(0xFF690005)
)

private val ForestDarkColorScheme = darkColorScheme(
    primary = NightForestPrimary,
    onPrimary = NightForestOnPrimary,
    primaryContainer = NightForestPrimaryContainer,
    onPrimaryContainer = ForestSageTint,
    secondary = NightEarthSecondary,
    onSecondary = NightEarthOnSecondary,
    secondaryContainer = Color(0xFF463222),
    onSecondaryContainer = EarthSandContainer,
    tertiary = Color(0xFFF4B961),
    onTertiary = Color(0xFF3E2200),
    tertiaryContainer = Color(0xFF5D3800),
    onTertiaryContainer = GirnarLionGoldSoft,
    background = NightForestBackground,
    onBackground = NightTextLight,
    surface = NightForestSurface,
    onSurface = NightTextLight,
    surfaceVariant = NightForestSurfaceHigh,
    onSurfaceVariant = NightTextMuted,
    outline = Color(0xFF556B5E),
    error = SosEmergencyDark,
    onError = Color(0xFF490005),
    errorContainer = Color(0xFF7D1111),
    onErrorContainer = Color(0xFFFFDAD6)
)

val ForestShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun KhodiyarForestTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) ForestDarkColorScheme else ForestLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = ForestShapes,
        content = content
    )
}
