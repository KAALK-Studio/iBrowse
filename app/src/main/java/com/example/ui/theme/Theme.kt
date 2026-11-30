package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val SayebanDarkScheme = darkColorScheme(
    primary = AccentDark,
    onPrimary = AccentDarkOnPrimary,
    primaryContainer = AccentDarkContainer,
    onPrimaryContainer = AccentDarkOnContainer,
    secondary = AccentDark,
    onSecondary = AccentDarkOnPrimary,
    secondaryContainer = DarkGraySurfaceVariant,
    onSecondaryContainer = DarkGrayTextPrimary,
    tertiary = StatusWarning,
    onTertiary = DarkGrayBg,
    error = StatusError,
    onError = DarkGrayBg,
    errorContainer = ColorTokens.DarkErrorContainer,
    onErrorContainer = DarkGrayTextPrimary,
    background = DarkGrayBg,
    onBackground = DarkGrayTextPrimary,
    surface = DarkGraySurface,
    onSurface = DarkGrayTextPrimary,
    surfaceVariant = DarkGraySurfaceVariant,
    onSurfaceVariant = DarkGrayTextSecondary,
    surfaceContainerHigh = DarkGraySurfaceHigh,
    outline = DarkGrayOutline
)

private val SayebanLightScheme = lightColorScheme(
    primary = AccentLight,
    onPrimary = AccentLightOnPrimary,
    primaryContainer = AccentLightContainer,
    onPrimaryContainer = AccentLightOnContainer,
    secondary = AccentLight,
    onSecondary = AccentLightOnPrimary,
    secondaryContainer = LightGraySurfaceVariant,
    onSecondaryContainer = LightGrayTextPrimary,
    tertiary = StatusWarning,
    onTertiary = LightGrayTextPrimary,
    error = StatusError,
    onError = LightGrayBg,
    errorContainer = ColorTokens.LightErrorContainer,
    onErrorContainer = LightGrayTextPrimary,
    background = LightGrayBg,
    onBackground = LightGrayTextPrimary,
    surface = LightGraySurface,
    onSurface = LightGrayTextPrimary,
    surfaceVariant = LightGraySurfaceVariant,
    onSurfaceVariant = LightGrayTextSecondary,
    surfaceContainerHigh = LightGraySurfaceHigh,
    outline = LightGrayOutline
)

private object ColorTokens {
    val DarkErrorContainer = androidx.compose.ui.graphics.Color(0xFF3A2426)
    val LightErrorContainer = androidx.compose.ui.graphics.Color(0xFFE3C9CB)
}

@Composable
fun SayebanTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) SayebanDarkScheme else SayebanLightScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
