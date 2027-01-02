package com.projectlethe.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.projectlethe.app.data.ThemeMode

// ---------------------------------------------------------------------------
// LETHE — Liquid Glass, three solid-background themes
//
// Light, Pure Black and Midnight share one glass system. The app background is
// a solid colour (no aurora/gradient); only the glass surfaces, pills and
// chips use subtle static gradients for the frosted look.
//
// The legacy token names are kept as state-aware getters so existing screens
// and components pick up the selected theme without a rewrite.
// ---------------------------------------------------------------------------

private data class LethePalette(
    val light: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val surfaceHighest: Color,
    val outline: Color,
    val teal: Color,
    val blue: Color,
    val amber: Color,
    val rose: Color,
    val violet: Color,
    val text: Color,
    val muted: Color,
    val onTeal: Color,
    val ink: Color,
    val glassFill: Color,
    val glassFillStrong: Color,
    val glassBorder: Color,
    val glassBorderSoft: Color,
    val glassHighlight: Color,
    val glassShadow: Color,
    val glassTop: Color,
    val glassBottom: Color,
    val glassHighlightTop: Color,
    val glassBorderTop: Color,
    val glassBorderMid: Color,
    val glassBorderBottom: Color,
    val well: Color,
    val primaryTop: Color,
    val primaryBottom: Color,
    val primaryText: Color,
    val tintedTop: Color,
    val tintedBottom: Color,
    val tintedText: Color,
    val glassButtonTop: Color,
    val glassButtonBottom: Color,
    val glassButtonText: Color,
    val destructiveTop: Color,
    val destructiveBottom: Color,
    val destructiveText: Color,
    val selectedTop: Color,
    val selectedBottom: Color,
    val selectedText: Color,
    val chipTop: Color,
    val chipBottom: Color,
    val chipBorderTop: Color,
    val chipBorderBottom: Color,
    val navTint: Color,
    val navSelectedTop: Color,
    val navSelectedBottom: Color,
    val navSelectedBorder: Color,
    val navSelectedText: Color
)

private val LightPalette = LethePalette(
    light = true,
    bg = Color(0xFFF2F4F8),
    surface = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFE9EEF6),
    surfaceHighest = Color(0xFFDDE5F0),
    outline = Color(0xFFC7D2E0),
    teal = Color(0xFF0F766E),
    blue = Color(0xFF2563EB),
    amber = Color(0xFFB45309),
    rose = Color(0xFFDC2626),
    violet = Color(0xFF6366F1),
    text = Color(0xFF0F172A),
    muted = Color(0xFF5B6678),
    onTeal = Color(0xFFFFFFFF),
    ink = Color(0xFFFFFFFF),
    glassFill = Color(0xB8FFFFFF),
    glassFillStrong = Color(0xD9FFFFFF),
    glassBorder = Color(0xFFD5DDEA),
    glassBorderSoft = Color(0xFFDDE5F0),
    glassHighlight = Color(0x99FFFFFF),
    glassShadow = Color(0x1F0F172A),
    glassTop = Color(0xE6FFFFFF),
    glassBottom = Color(0xCCFFFFFF),
    glassHighlightTop = Color(0x99FFFFFF),
    glassBorderTop = Color(0xFFD5DDEA),
    glassBorderMid = Color(0xFFE2E8F2),
    glassBorderBottom = Color(0xFFE8EDF5),
    well = Color(0xFFE7ECF4),
    primaryTop = Color(0xFF3B82F6),
    primaryBottom = Color(0xFF2563EB),
    primaryText = Color(0xFFFFFFFF),
    tintedTop = Color(0xFFDBEAFE),
    tintedBottom = Color(0xFFBFDBFE),
    tintedText = Color(0xFF1D4ED8),
    glassButtonTop = Color(0xFFEFF4FB),
    glassButtonBottom = Color(0xFFE4ECF7),
    glassButtonText = Color(0xFF0F172A),
    destructiveTop = Color(0x33DC2626),
    destructiveBottom = Color(0x1ADC2626),
    destructiveText = Color(0xFF991B1B),
    selectedTop = Color(0xFF2563EB),
    selectedBottom = Color(0xFF1D4ED8),
    selectedText = Color(0xFFFFFFFF),
    chipTop = Color(0xFFF1F5FB),
    chipBottom = Color(0xFFE8EEF8),
    chipBorderTop = Color(0xFFCBD5E1),
    chipBorderBottom = Color(0xFFDDE5F0),
    navTint = Color(0xE6FFFFFF),
    navSelectedTop = Color(0xFF2563EB),
    navSelectedBottom = Color(0xFF1D4ED8),
    navSelectedBorder = Color(0xFF2563EB),
    navSelectedText = Color(0xFFFFFFFF)
)

private val PureBlackPalette = LethePalette(
    light = false,
    bg = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceHigh = Color(0xFF0A0A0A),
    surfaceHighest = Color(0xFF141414),
    outline = Color(0xFF2A2A2A),
    teal = Color(0xFF5EEAD4),
    blue = Color(0xFF93BBFF),
    amber = Color(0xFFF6C667),
    rose = Color(0xFFFB7185),
    violet = Color(0xFFAEB7DE),
    text = Color(0xFFF5F5F5),
    muted = Color(0xFFA1A1AA),
    onTeal = Color(0xFF05201D),
    ink = Color(0xFF0A0D15),
    glassFill = Color(0x14FFFFFF),
    glassFillStrong = Color(0x24FFFFFF),
    glassBorder = Color(0x2EFFFFFF),
    glassBorderSoft = Color(0x14FFFFFF),
    glassHighlight = Color(0x24FFFFFF),
    glassShadow = Color(0x8C000000),
    glassTop = Color(0x14FFFFFF),
    glassBottom = Color(0x08FFFFFF),
    glassHighlightTop = Color(0x0DFFFFFF),
    glassBorderTop = Color(0x30FFFFFF),
    glassBorderMid = Color(0x14FFFFFF),
    glassBorderBottom = Color(0x0AFFFFFF),
    well = Color(0xFF0A0A0A),
    primaryTop = Color(0xFFFFFFFF),
    primaryBottom = Color(0xFFE2E8F4),
    primaryText = Color(0xFF0A0D15),
    tintedTop = Color(0xFFC4D9FF),
    tintedBottom = Color(0xFF93B7FF),
    tintedText = Color(0xFF0A0D15),
    glassButtonTop = Color(0x24FFFFFF),
    glassButtonBottom = Color(0x12FFFFFF),
    glassButtonText = Color(0xFFF5F5F5),
    destructiveTop = Color(0x4DFB7185),
    destructiveBottom = Color(0x24FB7185),
    destructiveText = Color(0xFFFFDDE2),
    selectedTop = Color(0xFFFFFFFF),
    selectedBottom = Color(0xFFE4EAF6),
    selectedText = Color(0xFF0A0D15),
    chipTop = Color(0x17FFFFFF),
    chipBottom = Color(0x0AFFFFFF),
    chipBorderTop = Color(0x33FFFFFF),
    chipBorderBottom = Color(0x12FFFFFF),
    navTint = Color(0xA6000000),
    navSelectedTop = Color(0x29FFFFFF),
    navSelectedBottom = Color(0x12FFFFFF),
    navSelectedBorder = Color(0x24FFFFFF),
    navSelectedText = Color(0xFFDCE8FF)
)

private val MidnightPalette = LethePalette(
    light = false,
    bg = Color(0xFF060A14),
    surface = Color(0xFF0E1422),
    surfaceHigh = Color(0xFF151C2C),
    surfaceHighest = Color(0xFF1D2638),
    outline = Color(0xFF2A3548),
    teal = Color(0xFF8BE0D2),
    blue = Color(0xFF9BBDFF),
    amber = Color(0xFFF0C98A),
    rose = Color(0xFFFF94A3),
    violet = Color(0xFFAEB7DE),
    text = Color(0xFFF4F6FB),
    muted = Color(0xFF9DA8BA),
    onTeal = Color(0xFF05201D),
    ink = Color(0xFF0A0D15),
    glassFill = Color(0x14FFFFFF),
    glassFillStrong = Color(0x24FFFFFF),
    glassBorder = Color(0x38FFFFFF),
    glassBorderSoft = Color(0x1CFFFFFF),
    glassHighlight = Color(0x2EFFFFFF),
    glassShadow = Color(0x8C000000),
    glassTop = Color(0x22FFFFFF),
    glassBottom = Color(0x0EFFFFFF),
    glassHighlightTop = Color(0x16FFFFFF),
    glassBorderTop = Color(0x4DFFFFFF),
    glassBorderMid = Color(0x1AFFFFFF),
    glassBorderBottom = Color(0x0BFFFFFF),
    well = Color(0xFF05070C),
    primaryTop = Color(0xFFFFFFFF),
    primaryBottom = Color(0xFFE2E8F4),
    primaryText = Color(0xFF0A0D15),
    tintedTop = Color(0xFFC4D9FF),
    tintedBottom = Color(0xFF93B7FF),
    tintedText = Color(0xFF0A0D15),
    glassButtonTop = Color(0x2BFFFFFF),
    glassButtonBottom = Color(0x13FFFFFF),
    glassButtonText = Color(0xFFF4F6FB),
    destructiveTop = Color(0x4DFB7185),
    destructiveBottom = Color(0x24FB7185),
    destructiveText = Color(0xFFFFDDE2),
    selectedTop = Color(0xFFFFFFFF),
    selectedBottom = Color(0xFFE4EAF6),
    selectedText = Color(0xFF0A0D15),
    chipTop = Color(0x1CFFFFFF),
    chipBottom = Color(0x0BFFFFFF),
    chipBorderTop = Color(0x3DFFFFFF),
    chipBorderBottom = Color(0x12FFFFFF),
    navTint = Color(0x8C0A0E17),
    navSelectedTop = Color(0x2EFFFFFF),
    navSelectedBottom = Color(0x12FFFFFF),
    navSelectedBorder = Color(0x29FFFFFF),
    navSelectedText = Color(0xFFDCE8FF)
)

private object LetheThemeState {
    var mode by mutableStateOf(ThemeMode.MIDNIGHT)
}

private fun currentPalette(): LethePalette = when (LetheThemeState.mode) {
    ThemeMode.LIGHT -> LightPalette
    ThemeMode.PURE_BLACK -> PureBlackPalette
    ThemeMode.MIDNIGHT -> MidnightPalette
}

// Base surfaces.
val LetheBg: Color get() = currentPalette().bg
val LetheSurface: Color get() = currentPalette().surface
val LetheSurfaceHigh: Color get() = currentPalette().surfaceHigh
val LetheSurfaceHighest: Color get() = currentPalette().surfaceHighest
val LetheOutline: Color get() = currentPalette().outline

// Accents.
val LetheTeal: Color get() = currentPalette().teal
val LetheBlue: Color get() = currentPalette().blue
val LetheAmber: Color get() = currentPalette().amber
val LetheRose: Color get() = currentPalette().rose
val LetheViolet: Color get() = currentPalette().violet

// Text.
val LetheText: Color get() = currentPalette().text
val LetheMuted: Color get() = currentPalette().muted
val LetheOnTeal: Color get() = currentPalette().onTeal
val LetheInk: Color get() = currentPalette().ink
val LetheAccent: Color get() = currentPalette().blue
val LetheDestructive: Color get() = currentPalette().rose
val LetheSuccess: Color get() = currentPalette().teal
val LetheIsLight: Boolean get() = currentPalette().light

// Liquid Glass tokens.
val LetheGlassFill: Color get() = currentPalette().glassFill
val LetheGlassFillStrong: Color get() = currentPalette().glassFillStrong
val LetheGlassBorder: Color get() = currentPalette().glassBorder
val LetheGlassBorderSoft: Color get() = currentPalette().glassBorderSoft
val LetheGlassHighlight: Color get() = currentPalette().glassHighlight
val LetheGlassShadow: Color get() = currentPalette().glassShadow
val LetheGlassTop: Color get() = currentPalette().glassTop
val LetheGlassBottom: Color get() = currentPalette().glassBottom
val LetheGlassHighlightTop: Color get() = currentPalette().glassHighlightTop
val LetheGlassBorderTop: Color get() = currentPalette().glassBorderTop
val LetheGlassBorderMid: Color get() = currentPalette().glassBorderMid
val LetheGlassBorderBottom: Color get() = currentPalette().glassBorderBottom
val LetheWell: Color get() = currentPalette().well

// Button / chip / nav tokens.
val LethePrimaryTop: Color get() = currentPalette().primaryTop
val LethePrimaryBottom: Color get() = currentPalette().primaryBottom
val LethePrimaryText: Color get() = currentPalette().primaryText
val LetheTintedTop: Color get() = currentPalette().tintedTop
val LetheTintedBottom: Color get() = currentPalette().tintedBottom
val LetheTintedText: Color get() = currentPalette().tintedText
val LetheGlassButtonTop: Color get() = currentPalette().glassButtonTop
val LetheGlassButtonBottom: Color get() = currentPalette().glassButtonBottom
val LetheGlassButtonText: Color get() = currentPalette().glassButtonText
val LetheDestructiveTop: Color get() = currentPalette().destructiveTop
val LetheDestructiveBottom: Color get() = currentPalette().destructiveBottom
val LetheDestructiveText: Color get() = currentPalette().destructiveText
val LetheSelectedTop: Color get() = currentPalette().selectedTop
val LetheSelectedBottom: Color get() = currentPalette().selectedBottom
val LetheSelectedText: Color get() = currentPalette().selectedText
val LetheChipTop: Color get() = currentPalette().chipTop
val LetheChipBottom: Color get() = currentPalette().chipBottom
val LetheChipBorderTop: Color get() = currentPalette().chipBorderTop
val LetheChipBorderBottom: Color get() = currentPalette().chipBorderBottom
val LetheNavTint: Color get() = currentPalette().navTint
val LetheNavSelectedTop: Color get() = currentPalette().navSelectedTop
val LetheNavSelectedBottom: Color get() = currentPalette().navSelectedBottom
val LetheNavSelectedBorder: Color get() = currentPalette().navSelectedBorder
val LetheNavSelectedText: Color get() = currentPalette().navSelectedText

// The old aurora tokens are kept only for source compatibility; the background
// no longer draws any gradient or aurora.
val LetheAuroraBlue = Color(0xFF2E63E8)
val LetheAuroraTeal = Color(0xFF0E9E97)
val LetheAuroraDeep = Color(0xFF1B2A6B)
val LetheAuroraWarm = Color(0xFF8A5A2B)

// Continuous corner radii used by the glass system.
val LetheShapeCard = RoundedCornerShape(30.dp)
val LetheShapePanel = RoundedCornerShape(34.dp)
val LetheShapeControl = RoundedCornerShape(20.dp)
val LetheShapePill = RoundedCornerShape(999.dp)

private fun colorSchemeFor(p: LethePalette): ColorScheme =
    if (p.light) {
        lightColorScheme(
            primary = p.blue,
            onPrimary = p.ink,
            primaryContainer = Color(0xFFDBEAFE),
            onPrimaryContainer = Color(0xFF1E3A8A),
            secondary = p.teal,
            onSecondary = p.ink,
            secondaryContainer = Color(0xFFCCFBF1),
            onSecondaryContainer = Color(0xFF134E4A),
            tertiary = p.amber,
            onTertiary = p.ink,
            tertiaryContainer = Color(0xFFFEF3C7),
            onTertiaryContainer = Color(0xFF78350F),
            background = p.bg,
            onBackground = p.text,
            surface = p.surface,
            onSurface = p.text,
            surfaceVariant = p.surfaceHigh,
            onSurfaceVariant = p.muted,
            surfaceTint = Color.Transparent,
            outline = p.outline,
            outlineVariant = Color(0xFFDCE3EC),
            error = p.rose,
            onError = Color(0xFFFFFFFF),
            errorContainer = Color(0xFFFEE2E2),
            onErrorContainer = Color(0xFF7F1D1D),
            scrim = Color(0x99000000)
        )
    } else {
        darkColorScheme(
            primary = p.blue,
            onPrimary = p.ink,
            primaryContainer = Color(0xFF233A66),
            onPrimaryContainer = Color(0xFFDCE8FF),
            secondary = p.teal,
            onSecondary = p.ink,
            secondaryContainer = Color(0xFF173F3B),
            onSecondaryContainer = Color(0xFFD3F7F1),
            tertiary = p.amber,
            onTertiary = p.ink,
            tertiaryContainer = Color(0xFF3D2F17),
            onTertiaryContainer = Color(0xFFFFE7C2),
            background = p.bg,
            onBackground = p.text,
            surface = p.surface,
            onSurface = p.text,
            surfaceVariant = p.surfaceHigh,
            onSurfaceVariant = p.muted,
            surfaceTint = Color.Transparent,
            outline = p.outline,
            outlineVariant = Color(0xFF232A38),
            error = p.rose,
            onError = Color(0xFF2A0A10),
            errorContainer = Color(0xFF4A121D),
            onErrorContainer = Color(0xFFFFD9DE),
            scrim = Color(0xCC000000)
        )
    }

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
fun LetheTheme(themeMode: ThemeMode = ThemeMode.MIDNIGHT, content: @Composable () -> Unit) {
    LetheThemeState.mode = themeMode
    MaterialTheme(
        colorScheme = colorSchemeFor(currentPalette()),
        typography = LetheTypography,
        shapes = LetheShapes,
        content = content
    )
}
