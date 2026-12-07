package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ZiVpnDarkColorScheme = darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = EmeraldOnPrimary,
    primaryContainer = EmeraldDeepContainer,
    onPrimaryContainer = EmeraldMint,
    secondary = CyanTelemetry,
    onSecondary = EmeraldOnPrimary,
    secondaryContainer = EmeraldSurfaceHigh,
    onSecondaryContainer = EmeraldTextPrimary,
    tertiary = VipGold,
    onTertiary = EmeraldVoid,
    background = EmeraldVoid,
    onBackground = EmeraldTextPrimary,
    surface = EmeraldSurface,
    onSurface = EmeraldTextPrimary,
    surfaceVariant = EmeraldSurfaceElevated,
    onSurfaceVariant = EmeraldTextSecondary,
    surfaceContainerLowest = EmeraldVoid,
    surfaceContainerLow = EmeraldSurface,
    surfaceContainer = EmeraldSurfaceElevated,
    surfaceContainerHigh = EmeraldSurfaceHigh,
    outline = EmeraldBorder,
    outlineVariant = EmeraldBorderBright,
    error = CrimsonDisconnected,
    onError = EmeraldTextPrimary
)

val ZiVpnShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun ZiVpnTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ZiVpnDarkColorScheme,
        typography = ZiVpnTypography,
        shapes = ZiVpnShapes,
        content = content
    )
}
