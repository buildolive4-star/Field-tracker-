package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val FieldPulseLightColors = lightColorScheme(
    primary = Navy900,
    onPrimary = PureWhite,
    primaryContainer = Cobalt100,
    onPrimaryContainer = Navy900,
    secondary = Cobalt600,
    onSecondary = PureWhite,
    secondaryContainer = Sky100,
    onSecondaryContainer = Navy800,
    tertiary = Emerald600,
    onTertiary = PureWhite,
    tertiaryContainer = Emerald100,
    onTertiaryContainer = Emerald900,
    background = Slate50,
    onBackground = Slate900,
    surface = PureWhite,
    onSurface = Slate900,
    surfaceVariant = Slate100,
    onSurfaceVariant = Slate600,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = Slate50,
    surfaceContainer = Slate100,
    surfaceContainerHigh = Slate200,
    outline = Slate300,
    outlineVariant = Slate200,
    error = Coral600,
    onError = PureWhite,
    errorContainer = Coral100,
    onErrorContainer = Coral900
)

private val FieldPulseDarkColors = darkColorScheme(
    primary = Cyan400,
    onPrimary = Navy950,
    primaryContainer = Navy800,
    onPrimaryContainer = PureWhite,
    secondary = Cobalt500,
    onSecondary = PureWhite,
    secondaryContainer = DarkSurfaceHigh,
    onSecondaryContainer = Cyan400,
    tertiary = Emerald600,
    onTertiary = PureWhite,
    tertiaryContainer = Emerald900,
    onTertiaryContainer = Emerald100,
    background = DarkCanvas,
    onBackground = PureWhite,
    surface = DarkSurface,
    onSurface = PureWhite,
    surfaceVariant = DarkSurfaceHigh,
    onSurfaceVariant = Slate300,
    surfaceContainerLowest = DarkCanvas,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceHigh,
    surfaceContainerHigh = Navy800,
    outline = DarkOutline,
    outlineVariant = DarkSurfaceHigh,
    error = Coral600,
    onError = PureWhite,
    errorContainer = Coral900,
    onErrorContainer = Coral100
)

val FieldPulseShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun FieldPulseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) FieldPulseDarkColors else FieldPulseLightColors
    MaterialTheme(
        colorScheme = colorScheme,
        typography = FieldPulseTypography,
        shapes = FieldPulseShapes,
        content = content
    )
}
