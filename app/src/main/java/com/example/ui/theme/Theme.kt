package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

val KrypticDarkColorScheme = darkColorScheme(
    primary = BrandPrimaryAccent,
    onPrimary = BrandOnPrimary,
    primaryContainer = BrandPrimaryContainer,
    onPrimaryContainer = BrandOnPrimaryContainer,
    secondary = BrandSecondaryAccent,
    onSecondary = BrandOnSecondary,
    secondaryContainer = BrandSecondaryContainer,
    onSecondaryContainer = BrandOnSecondaryContainer,
    tertiary = BrandTertiaryAccent,
    onTertiary = BrandOnTertiary,
    tertiaryContainer = BrandTertiaryContainer,
    onTertiaryContainer = BrandOnTertiaryContainer,
    error = BrandAlertRed,
    onError = BrandOnAlertRed,
    errorContainer = BrandAlertRedContainer,
    onErrorContainer = BrandOnAlertRedContainer,
    background = ObsidianBackground,
    onBackground = ObsidianOnSurface,
    surface = ObsidianSurface,
    onSurface = ObsidianOnSurface,
    surfaceVariant = ObsidianContainerHigh,
    onSurfaceVariant = ObsidianOnSurfaceVariant,
    surfaceContainerLowest = ObsidianContainerLowest,
    surfaceContainerLow = ObsidianContainerLow,
    surfaceContainer = ObsidianContainer,
    surfaceContainerHigh = ObsidianContainerHigh,
    surfaceContainerHighest = ObsidianContainerHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant
)

val KrypticLightColorScheme = lightColorScheme(
    primary = BrandPrimaryContainer,
    onPrimary = BrandOnPrimaryContainer,
    primaryContainer = BrandOnPrimaryContainer,
    onPrimaryContainer = BrandOnPrimary,
    secondary = BrandSecondaryContainer,
    onSecondary = BrandOnSecondaryContainer,
    secondaryContainer = BrandOnSecondaryContainer,
    onSecondaryContainer = BrandOnSecondary,
    tertiary = BrandTertiaryContainer,
    onTertiary = BrandOnTertiaryContainer,
    tertiaryContainer = BrandOnTertiaryContainer,
    onTertiaryContainer = BrandOnTertiary,
    error = BrandAlertRedContainer,
    onError = BrandOnAlertRedContainer,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant
)

// Expressive bold shapes with generous corner radii
val KrypticShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun KrypticDysmantleTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) KrypticDarkColorScheme else KrypticLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = KrypticTypography,
        shapes = KrypticShapes,
        content = content
    )
}
