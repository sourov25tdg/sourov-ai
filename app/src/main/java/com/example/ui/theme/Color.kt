package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Existing Dark Palette Tokens (Preserved for compatibility)
val JarvisObsidian = Color(0xFF060B14)
val JarvisSurface = Color(0xFF0E1726)
val JarvisSurfaceElevated = Color(0xFF152236)
val JarvisSurfaceHighlight = Color(0xFF1D304A)

val JarvisCyan = Color(0xFF22D3EE)
val JarvisCyanDeep = Color(0xFF0891B2)
val JarvisBlue = Color(0xFF3B82F6)
val JarvisSky = Color(0xFF38BDF8)
val JarvisUserBubble = Color(0xFF0E3A4D)
val JarvisUserBubbleBorder = Color(0xFF22D3EE)
val JarvisAiBubble = Color(0xFF131E30)

val JarvisTextPrimary = Color(0xFFF1F5F9)
val JarvisTextSecondary = Color(0xFF94A3B8)
val JarvisTextOnCyan = Color(0xFF04141D)

val JarvisBorder = Color(0xFF263B57)
val JarvisAmberSurface = Color(0xFF251B0B)
val JarvisAmberBorder = Color(0xFF6B4E16)
val JarvisAmberText = Color(0xFFFBBF24)

val JarvisMicActive = Color(0xFFEF4444)
val JarvisError = Color(0xFFF87171)
val JarvisSuccess = Color(0xFF34D399)

// Light Glassmorphism Tokens
val JarvisLightCanvas = Color(0xFFEAF3FC)
val JarvisLightSurface = Color(0xFFF5FAFF)
val JarvisLightSurfaceElevated = Color(0xFFFFFFFF)
val JarvisLightSurfaceHighlight = Color(0xFFDCF0FA)
val JarvisLightTextPrimary = Color(0xFF0F172A)
val JarvisLightTextSecondary = Color(0xFF475569)
val JarvisLightCyanAccent = Color(0xFF0284C7)
val JarvisLightBlueAccent = Color(0xFF2563EB)
val JarvisLightBorder = Color(0xFFBFD9EE)
val JarvisLightError = Color(0xFFDC2626)
val JarvisLightSuccess = Color(0xFF059669)
val JarvisLightAmberText = Color(0xFFB45309)
val JarvisLightAmberSurface = Color(0xFFFEF3C7)
val JarvisLightAmberBorder = Color(0xFFF59E0B)

data class JarvisGlassPalette(
    val isDark: Boolean,
    val backgroundTop: Color,
    val backgroundMid: Color,
    val backgroundBottom: Color,
    val orbCyan: Color,
    val orbBlue: Color,
    val glassSurface: Color,
    val glassSurfaceElevated: Color,
    val glassSurfaceHighlight: Color,
    val glassBorder: Color,
    val glassBorderBright: Color,
    val glassTopSheen: Color,
    val glassShadow: Color,
    val accentCyan: Color,
    val accentBlue: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textOnAccent: Color,
    val userBubble: Color,
    val userBubbleBorder: Color,
    val aiBubble: Color,
    val success: Color,
    val error: Color,
    val warningText: Color,
    val warningSurface: Color,
    val warningBorder: Color,
    val micActive: Color,
)

val DarkGlassPalette = JarvisGlassPalette(
    isDark = true,
    backgroundTop = Color(0xFF050A14),
    backgroundMid = Color(0xFF0A1426),
    backgroundBottom = Color(0xFF070E1A),
    orbCyan = Color(0xFF06B6D4).copy(alpha = 0.28f),
    orbBlue = Color(0xFF2563EB).copy(alpha = 0.25f),
    glassSurface = Color(0xFF101B2E).copy(alpha = 0.72f),
    glassSurfaceElevated = Color(0xFF16253E).copy(alpha = 0.68f),
    glassSurfaceHighlight = Color(0xFF1D3554).copy(alpha = 0.78f),
    glassBorder = Color(0xFF38BDF8).copy(alpha = 0.22f),
    glassBorderBright = Color(0xFF22D3EE).copy(alpha = 0.55f),
    glassTopSheen = Color.White.copy(alpha = 0.08f),
    glassShadow = Color.Black.copy(alpha = 0.40f),
    accentCyan = JarvisCyan,
    accentBlue = JarvisBlue,
    textPrimary = JarvisTextPrimary,
    textSecondary = JarvisTextSecondary,
    textOnAccent = JarvisTextOnCyan,
    userBubble = Color(0xFF0D4259).copy(alpha = 0.78f),
    userBubbleBorder = JarvisCyan.copy(alpha = 0.55f),
    aiBubble = Color(0xFF132035).copy(alpha = 0.74f),
    success = JarvisSuccess,
    error = JarvisError,
    warningText = JarvisAmberText,
    warningSurface = JarvisAmberSurface.copy(alpha = 0.80f),
    warningBorder = JarvisAmberBorder,
    micActive = JarvisMicActive,
)

val LightGlassPalette = JarvisGlassPalette(
    isDark = false,
    backgroundTop = Color(0xFFE6F2FE),
    backgroundMid = Color(0xFFF3F8FF),
    backgroundBottom = Color(0xFFE2EFFC),
    orbCyan = Color(0xFF22D3EE).copy(alpha = 0.28f),
    orbBlue = Color(0xFF3B82F6).copy(alpha = 0.22f),
    glassSurface = Color(0xFFFFFFFF).copy(alpha = 0.78f),
    glassSurfaceElevated = Color(0xFFFFFFFF).copy(alpha = 0.70f),
    glassSurfaceHighlight = Color(0xFFE0F2FE).copy(alpha = 0.85f),
    glassBorder = Color(0xFF0284C7).copy(alpha = 0.20f),
    glassBorderBright = Color(0xFF0284C7).copy(alpha = 0.58f),
    glassTopSheen = Color.White.copy(alpha = 0.65f),
    glassShadow = Color(0xFF0F172A).copy(alpha = 0.10f),
    accentCyan = JarvisLightCyanAccent,
    accentBlue = JarvisLightBlueAccent,
    textPrimary = JarvisLightTextPrimary,
    textSecondary = JarvisLightTextSecondary,
    textOnAccent = Color.White,
    userBubble = Color(0xFFDBEAFE).copy(alpha = 0.86f),
    userBubbleBorder = JarvisLightBlueAccent.copy(alpha = 0.45f),
    aiBubble = Color(0xFFFFFFFF).copy(alpha = 0.82f),
    success = JarvisLightSuccess,
    error = JarvisLightError,
    warningText = JarvisLightAmberText,
    warningSurface = JarvisLightAmberSurface.copy(alpha = 0.88f),
    warningBorder = JarvisLightAmberBorder,
    micActive = JarvisMicActive,
)
