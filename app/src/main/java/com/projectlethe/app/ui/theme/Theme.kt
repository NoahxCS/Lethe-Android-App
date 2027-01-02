package com.projectlethe.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---------------------------------------------------------------------------
// LETHE — Liquid Glass
//
// Deep graphite/navy base with soft aurora light, frosted translucent panels
// and a restrained white + soft blue/teal accent palette. No neon glow, no
// purple gradients, no serif display or monospace-everywhere typography.
//
// Legacy token names are kept so untouched screens keep compiling; only the
// values (and the type scale) changed.
// ---------------------------------------------------------------------------

// Base surfaces.
val LetheBg = Color(0xFF06080E)
val LetheSurface = Color(0xFF10141D)
val LetheSurfaceHigh = Color(0xFF171C27)
val LetheSurfaceHighest = Color(0xFF1F2532)
val LetheOutline = Color(0xFF2B3242)

// Accents.
val LetheTeal = Color(0xFF8BE0D2)   // soft mint — positive / success
val LetheBlue = Color(0xFF9BBDFF)   // soft sky — primary accent
val LetheAmber = Color(0xFFF0C98A)  // warm sand — caution
val LetheRose = Color(0xFFFF94A3)   // soft coral — destructive / error
val LetheViolet = Color(0xFFAEB7DE) // legacy token; muted periwinkle, not used in gradients

// Text.
val LetheText = Color(0xFFF4F6FB)
val LetheMuted = Color(0xFF9DA8BA)
val LetheOnTeal = Color(0xFF05201D)

// Liquid Glass tokens.
val LetheInk = Color(0xFF0A0D15)
val LetheAccent = LetheBlue
val LetheDestructive = LetheRose
val LetheSuccess = LetheTeal
val LetheGlassFill = Color(0x14FFFFFF)       // 8% white
val LetheGlassFillStrong = Color(0x24FFFFFF) // 14% white
val LetheGlassBorder = Color(0x38FFFFFF)     // 22% white
val LetheGlassBorderSoft = Color(0x1CFFFFFF) // 11% white
val LetheGlassHighlight = Color(0x2EFFFFFF)  // top inner light
val LetheGlassShadow = Color(0xFF000000)

// Atmospheric backdrop (aurora orbs).
val LetheAuroraBlue = Color(0xFF2E63E8)
val LetheAuroraTeal = Color(0xFF0E9E97)
val LetheAuroraDeep = Color(0xFF1B2A6B)
val LetheAuroraWarm = Color(0xFF8A5A2B)

// Continuous corner radii used by the glass system.
val LetheShapeCard = RoundedCornerShape(30.dp)
val LetheShapePanel = RoundedCornerShape(34.dp)
val LetheShapeControl = RoundedCornerShape(20.dp)
val LetheShapePill = RoundedCornerShape(999.dp)

private val LetheColorScheme = darkColorScheme(
    primary = LetheBlue,
    onPrimary = LetheInk,
    primaryContainer = Color(0xFF233A66),
    onPrimaryContainer = Color(0xFFDCE8FF),
    secondary = LetheTeal,
    onSecondary = LetheInk,
    secondaryContainer = Color(0xFF173F3B),
    onSecondaryContainer = Color(0xFFD3F7F1),
    tertiary = LetheAmber,
    onTertiary = LetheInk,
    tertiaryContainer = Color(0xFF3D2F17),
    onTertiaryContainer = Color(0xFFFFE7C2),
    background = LetheBg,
    onBackground = LetheText,
    surface = LetheSurface,
    onSurface = LetheText,
    surfaceVariant = LetheSurfaceHigh,
    onSurfaceVariant = LetheMuted,
    surfaceTint = Color.Transparent,
    outline = LetheOutline,
    outlineVariant = Color(0xFF232A38),
    error = LetheRose,
    onError = Color(0xFF2A0A10),
    errorContainer = Color(0xFF4A121D),
    onErrorContainer = Color(0xFFFFD9DE),
    scrim = Color(0xCC000000)
)

private val LetheTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold,
        fontSize = 42.sp, lineHeight = 46.sp, letterSpacing = (-0.9).sp
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold,
        fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-0.8).sp
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold,
        fontSize = 32.sp, lineHeight = 37.sp, letterSpacing = (-0.6).sp
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold,
        fontSize = 30.sp, lineHeight = 35.sp, letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold,
        fontSize = 27.sp, lineHeight = 33.sp, letterSpacing = (-0.4).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp, lineHeight = 23.sp, letterSpacing = (-0.1).sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp, lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal,
        fontSize = 16.sp, lineHeight = 24.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal,
        fontSize = 14.5.sp, lineHeight = 21.sp, letterSpacing = 0.05.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp, lineHeight = 18.sp, letterSpacing = 0.1.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp, lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium,
        fontSize = 12.5.sp, lineHeight = 16.sp, letterSpacing = 0.2.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.4.sp
    )
)

private val LetheShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(34.dp)
)

@Composable
fun LetheTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LetheColorScheme,
        typography = LetheTypography,
        shapes = LetheShapes,
        content = content
    )
}
