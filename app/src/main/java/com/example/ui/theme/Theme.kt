package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

enum class ThemeMode(val id: String, val labelEn: String, val labelBn: String) {
    DARK("dark", "Dark Glass", "ডার্ক গ্লাস"),
    LIGHT("light", "Light Glass", "লাইট গ্লাস"),
    SYSTEM("system", "System", "সিস্টেম"),
}

val LocalJarvisGlassPalette = staticCompositionLocalOf { DarkGlassPalette }

object JarvisThemeTokens {
    val glass: JarvisGlassPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalJarvisGlassPalette.current
}

private val JarvisDarkColorScheme = darkColorScheme(
    primary = JarvisCyan,
    onPrimary = JarvisTextOnCyan,
    primaryContainer = JarvisUserBubble,
    onPrimaryContainer = JarvisTextPrimary,
    secondary = JarvisBlue,
    onSecondary = JarvisTextPrimary,
    secondaryContainer = JarvisSurfaceHighlight,
    onSecondaryContainer = JarvisTextPrimary,
    tertiary = JarvisCyanDeep,
    background = JarvisObsidian,
    onBackground = JarvisTextPrimary,
    surface = JarvisSurface,
    onSurface = JarvisTextPrimary,
    surfaceVariant = JarvisSurfaceElevated,
    onSurfaceVariant = JarvisTextSecondary,
    outline = JarvisBorder,
    error = JarvisError,
    onError = JarvisTextOnCyan,
)

private val JarvisLightColorScheme = lightColorScheme(
    primary = JarvisLightCyanAccent,
    onPrimary = androidx.compose.ui.graphics.Color.White,
    primaryContainer = JarvisLightSurfaceHighlight,
    onPrimaryContainer = JarvisLightTextPrimary,
    secondary = JarvisLightBlueAccent,
    onSecondary = androidx.compose.ui.graphics.Color.White,
    secondaryContainer = JarvisLightSurfaceHighlight,
    onSecondaryContainer = JarvisLightTextPrimary,
    tertiary = JarvisCyanDeep,
    background = JarvisLightCanvas,
    onBackground = JarvisLightTextPrimary,
    surface = JarvisLightSurface,
    onSurface = JarvisLightTextPrimary,
    surfaceVariant = JarvisLightSurfaceElevated,
    onSurfaceVariant = JarvisLightTextSecondary,
    outline = JarvisLightBorder,
    error = JarvisLightError,
    onError = androidx.compose.ui.graphics.Color.White,
)

@Composable
fun JarvisTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
    }
    val colorScheme = if (useDark) JarvisDarkColorScheme else JarvisLightColorScheme
    val glassPalette = if (useDark) DarkGlassPalette else LightGlassPalette

    CompositionLocalProvider(LocalJarvisGlassPalette provides glassPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = JarvisTypography,
            content = content,
        )
    }
}
