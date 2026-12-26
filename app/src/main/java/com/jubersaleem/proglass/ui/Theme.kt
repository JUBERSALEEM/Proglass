package com.jubersaleem.proglass.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** ProGlass brand palette: deep glass navy + teal (matches the launcher icon). */
object Brand {
    val Navy = Color(0xFF0B2239)
    val NavyLight = Color(0xFF14456E)
    val Teal = Color(0xFF19B8A6)
    val TealDark = Color(0xFF0E8A7B)
    val GlassLight = Color(0xFFBFEFF7)
    val Ink = Color(0xFF18222E)
}

private val LightColors = lightColorScheme(
    primary = Brand.Navy,
    onPrimary = Color.White,
    secondary = Brand.TealDark,
    onSecondary = Color.White,
    tertiary = Brand.Teal,
    background = Color(0xFFF4F7FA),
    onBackground = Brand.Ink,
    surface = Color.White,
    onSurface = Brand.Ink,
    surfaceVariant = Color(0xFFE8EEF3),
    onSurfaceVariant = Color(0xFF43536A),
    error = Color(0xFFB3261E),
    outline = Color(0xFFC3CEDA),
)

private val DarkColors = darkColorScheme(
    primary = Brand.GlassLight,
    onPrimary = Brand.Navy,
    secondary = Brand.Teal,
    onSecondary = Brand.Navy,
    tertiary = Brand.Teal,
    background = Color(0xFF0A1622),
    onBackground = Color(0xFFE6EEF5),
    surface = Color(0xFF122435),
    onSurface = Color(0xFFE6EEF5),
    surfaceVariant = Color(0xFF1B344D),
    onSurfaceVariant = Color(0xFFA9BCD1),
    error = Color(0xFFFFB4AB),
    outline = Color(0xFF3A546E),
)

private val AppTypography = Typography(
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 26.sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 21.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 19.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 12.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
)

@Composable
fun ProGlassTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        typography = AppTypography,
        content = content,
    )
}
