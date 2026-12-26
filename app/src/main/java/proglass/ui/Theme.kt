package proglass.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * ProGlass has TWO SEPARATE themes (never mixed), selectable in
 * About → Defaults:
 *  - "Business": the original flat, professional navy/white design
 *    (sharp-ish corners, hairline borders, plain cards).
 *  - "Clay": claymorphism — inflated matte pieces with big radii, soft
 *    deep shadows and inset field wells on a matte board.
 * Both keep the same navy/teal brand palette and follow the system
 * light/dark setting. Components branch on [LocalClayMode].
 */
object Brand {
    // Rich glass-blue palette (the app is for glass): deep sapphire navy,
    // bright glass blue and aqua-teal highlights over pale ice surfaces.
    val Navy = Color(0xFF0A3D91)       // rich royal blue (primary)
    val NavyDeep = Color(0xFF062B5B)   // deepest sapphire (hero gradient)
    val NavyLight = Color(0xFF1466B8)  // bright glass blue
    val Teal = Color(0xFF12B5A5)
    val TealDark = Color(0xFF0B8A7D)
    val GlassLight = Color(0xFFC7E9FF)
    val Ink = Color(0xFF10233B)

    // Clay tokens (light)
    val Board = Color(0xFFE6ECF5)
    val ClaySurface = Color(0xFFFFFFFF)
    val ClaySurfaceLow = Color(0xFFEFF3FA)
    val ClayInset = Color(0xFFE7EDF6)
    val ClayEdge = Color(0xFFFFFFFF)
    val ClayShadow = Color(0xFF8FA3C4)

    // Clay tokens (dark)
    val BoardDark = Color(0xFF0A1622)
    val ClaySurfaceDark = Color(0xFF16293F)
    val ClaySurfaceLowDark = Color(0xFF102236)
    val ClayInsetDark = Color(0xFF0C1B2E)

    const val MODE_CLAY = "Clay"
    const val MODE_BUSINESS = "Business"
}

/** true = Claymorphism surfaces; false = flat Business surfaces. */
val LocalClayMode = staticCompositionLocalOf { true }

// ── Business theme (original flat professional) ─────────────────────────────
private val BusinessLight = lightColorScheme(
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

private val BusinessDark = darkColorScheme(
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

private val BusinessShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

// ── Clay theme (claymorphism on the matte board) ────────────────────────────
private val ClayLight = lightColorScheme(
    primary = Brand.Navy,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD7E6F7),
    onPrimaryContainer = Brand.Navy,
    secondary = Brand.TealDark,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD3F0EB),
    onSecondaryContainer = Color(0xFF064E45),
    tertiary = Brand.Teal,
    background = Brand.Board,
    onBackground = Brand.Ink,
    surface = Brand.ClaySurface,
    onSurface = Brand.Ink,
    surfaceVariant = Brand.ClaySurfaceLow,
    onSurfaceVariant = Color(0xFF43536A),
    surfaceContainer = Brand.ClaySurface,
    surfaceContainerHigh = Brand.ClaySurfaceLow,
    surfaceContainerHighest = Brand.ClayInset,
    error = Color(0xFFB3261E),
    outline = Color(0xFFB9C7DB),
    outlineVariant = Color(0xFFD3DEEC),
)

private val ClayDark = darkColorScheme(
    primary = Brand.GlassLight,
    onPrimary = Brand.Navy,
    primaryContainer = Brand.NavyLight,
    onPrimaryContainer = Color.White,
    secondary = Brand.Teal,
    onSecondary = Brand.Navy,
    tertiary = Brand.Teal,
    background = Brand.BoardDark,
    onBackground = Color(0xFFE6EEF5),
    surface = Brand.ClaySurfaceDark,
    onSurface = Color(0xFFE6EEF5),
    surfaceVariant = Brand.ClaySurfaceLowDark,
    onSurfaceVariant = Color(0xFFA9BCD1),
    surfaceContainer = Brand.ClaySurfaceDark,
    surfaceContainerHigh = Brand.ClaySurfaceLowDark,
    surfaceContainerHighest = Brand.ClayInsetDark,
    error = Color(0xFFFFB4AB),
    outline = Color(0xFF3A546E),
    outlineVariant = Color(0xFF27405C),
)

private val ClayShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

private val AppTypography = Typography(
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 24.sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 20.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 18.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 15.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 13.5.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 11.5.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 11.sp),
)

@Composable
fun ProGlassTheme(themeMode: String = Brand.MODE_CLAY, content: @Composable () -> Unit) {
    val clay = themeMode != Brand.MODE_BUSINESS
    val dark = isSystemInDarkTheme()
    val scheme = when {
        clay && dark -> ClayDark
        clay -> ClayLight
        dark -> BusinessDark
        else -> BusinessLight
    }
    CompositionLocalProvider(LocalClayMode provides clay) {
        MaterialTheme(
            colorScheme = scheme,
            typography = AppTypography,
            shapes = if (clay) ClayShapes else BusinessShapes,
            content = content,
        )
    }
}
