package proglass.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * ProGlass brand palette: deep glass navy + teal (matches the launcher icon).
 *
 * CLAYMORPHISM design system (business navy kept):
 * every surface is a soft, inflated "clay" piece — large corner radii,
 * a matte vertical gradient, a bright top-left highlight edge, a faint
 * bottom edge, and a deep soft outer shadow — floating on a slightly
 * darker matte "board" background. See `GlassCard` in Common.kt.
 */
object Brand {
    val Navy = Color(0xFF0B2239)
    val NavyLight = Color(0xFF14456E)
    val Teal = Color(0xFF19B8A6)
    val TealDark = Color(0xFF0E8A7B)
    val GlassLight = Color(0xFFBFEFF7)
    val Ink = Color(0xFF18222E)

    // Clay tokens (light)
    val Board = Color(0xFFE6ECF5)          // matte board behind the clay pieces
    val ClaySurface = Color(0xFFFFFFFF)    // main clay body
    val ClaySurfaceLow = Color(0xFFEFF3FA)  // clay gradient foot / inset wells
    val ClayInset = Color(0xFFE7EDF6)      // pressed/inset field wells
    val ClayEdge = Color(0xFFFFFFFF)       // top-left highlight edge
    val ClayShadow = Color(0xFF8FA3C4)     // soft shadow tint on the board

    // Clay tokens (dark)
    val BoardDark = Color(0xFF0A1622)
    val ClaySurfaceDark = Color(0xFF16293F)
    val ClaySurfaceLowDark = Color(0xFF102236)
    val ClayInsetDark = Color(0xFF0C1B2E)
}

private val LightColors = lightColorScheme(
    primary = Brand.Navy,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD9E4F2),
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

private val DarkColors = darkColorScheme(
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

/** Big, soft radii everywhere — the inflated clay silhouette. */
private val ClayShapes = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(26.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(32.dp),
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
fun ProGlassTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        typography = AppTypography,
        shapes = ClayShapes,
        content = content,
    )
}
