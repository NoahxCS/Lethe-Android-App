package com.projectlethe.app.ui

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.projectlethe.app.ui.theme.LetheAccent
import com.projectlethe.app.ui.theme.LetheAmber
import com.projectlethe.app.ui.theme.LetheAuroraBlue
import com.projectlethe.app.ui.theme.LetheAuroraDeep
import com.projectlethe.app.ui.theme.LetheAuroraTeal
import com.projectlethe.app.ui.theme.LetheAuroraWarm
import com.projectlethe.app.ui.theme.LetheBg
import com.projectlethe.app.ui.theme.LetheBlue
import com.projectlethe.app.ui.theme.LetheChipBorderBottom
import com.projectlethe.app.ui.theme.LetheChipBorderTop
import com.projectlethe.app.ui.theme.LetheChipBottom
import com.projectlethe.app.ui.theme.LetheChipTop
import com.projectlethe.app.ui.theme.LetheDestructiveBottom
import com.projectlethe.app.ui.theme.LetheDestructiveText
import com.projectlethe.app.ui.theme.LetheDestructiveTop
import com.projectlethe.app.ui.theme.LetheGlassBorderBottom
import com.projectlethe.app.ui.theme.LetheGlassBorderMid
import com.projectlethe.app.ui.theme.LetheGlassBorderSoft
import com.projectlethe.app.ui.theme.LetheGlassBorderTop
import com.projectlethe.app.ui.theme.LetheGlassBottom
import com.projectlethe.app.ui.theme.LetheGlassButtonBottom
import com.projectlethe.app.ui.theme.LetheGlassButtonText
import com.projectlethe.app.ui.theme.LetheGlassButtonTop
import com.projectlethe.app.ui.theme.LetheGlassHighlightTop
import com.projectlethe.app.ui.theme.LetheGlassShadow
import com.projectlethe.app.ui.theme.LetheGlassTop
import com.projectlethe.app.ui.theme.LetheInk
import com.projectlethe.app.ui.theme.LetheMuted
import com.projectlethe.app.ui.theme.LetheNavSelectedBorder
import com.projectlethe.app.ui.theme.LetheNavSelectedBottom
import com.projectlethe.app.ui.theme.LetheNavSelectedText
import com.projectlethe.app.ui.theme.LetheNavSelectedTop
import com.projectlethe.app.ui.theme.LetheNavTint
import com.projectlethe.app.ui.theme.LetheOutline
import com.projectlethe.app.ui.theme.LethePrimaryBottom
import com.projectlethe.app.ui.theme.LethePrimaryText
import com.projectlethe.app.ui.theme.LethePrimaryTop
import com.projectlethe.app.ui.theme.LetheRose
import com.projectlethe.app.ui.theme.LetheSelectedBottom
import com.projectlethe.app.ui.theme.LetheSelectedText
import com.projectlethe.app.ui.theme.LetheSelectedTop
import com.projectlethe.app.ui.theme.LetheShapeCard
import com.projectlethe.app.ui.theme.LetheShapePanel
import com.projectlethe.app.ui.theme.LetheShapePill
import com.projectlethe.app.ui.theme.LetheSurface
import com.projectlethe.app.ui.theme.LetheSurfaceHigh
import com.projectlethe.app.ui.theme.LetheSurfaceHighest
import com.projectlethe.app.ui.theme.LetheTeal
import com.projectlethe.app.ui.theme.LetheText
import com.projectlethe.app.ui.theme.LetheTintedBottom
import com.projectlethe.app.ui.theme.LetheTintedText
import com.projectlethe.app.ui.theme.LetheTintedTop
import com.projectlethe.app.ui.theme.LetheWell
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// ===========================================================================
// Liquid Glass foundation
// ===========================================================================

/**
 * The Liquid Glass surface: a frosted fill (layered white gradients), a soft
 * inner top light, an optional colour tint / radial sheen, a 1px specular
 * gradient border and a gentle shadow. It is built from static gradients so
 * it looks the same on API 26–30 as on API 31+, without a per-frame blur.
 *
 * The modifier clips its content and, when [onClick] is provided, draws the
 * ripple on top of the glass. Apply it before any inner padding.
 */
fun Modifier.glassSurface(
    shape: Shape = LetheShapeCard,
    tint: Color = Color.Transparent,
    borderTint: Color? = null,
    sheen: Color = Color.Transparent,
    onClick: (() -> Unit)? = null,
    elevation: Dp = 20.dp,
    role: Role = Role.Button
): Modifier {
    var modifier = this
    if (elevation > 0.dp) {
        modifier = modifier.shadow(
            elevation = elevation,
            shape = shape,
            clip = false,
            ambientColor = LetheGlassShadow,
            spotColor = LetheGlassShadow
        )
    }
    modifier = modifier.clip(shape)
    modifier = modifier.drawWithCache {
        val fill = Brush.verticalGradient(
            colors = listOf(LetheGlassTop, LetheGlassBottom),
            startY = 0f,
            endY = size.height
        )
        val highlight = Brush.verticalGradient(
            colors = listOf(LetheGlassHighlightTop, Color.Transparent),
            startY = 0f,
            endY = size.height * 0.42f
        )
        val sheenBrush = if (sheen.alpha > 0.001f) {
            Brush.radialGradient(
                colors = listOf(sheen, Color.Transparent),
                center = Offset(size.width * 0.94f, -size.height * 0.06f),
                radius = size.width * 0.85f
            )
        } else {
            null
        }
        onDrawBehind {
            drawRect(fill)
            if (tint.alpha > 0.001f) drawRect(tint)
            if (sheenBrush != null) drawRect(sheenBrush)
            drawRect(highlight)
        }
    }
    val borderBrush = if (borderTint != null && borderTint.alpha > 0.001f) {
        Brush.linearGradient(
            colors = listOf(
                borderTint.copy(alpha = borderTint.alpha.coerceAtLeast(0.42f)),
                borderTint.copy(alpha = borderTint.alpha * 0.34f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                LetheGlassBorderTop,
                LetheGlassBorderMid,
                LetheGlassBorderBottom
            )
        )
    }
    modifier = modifier.border(width = 1.dp, brush = borderBrush, shape = shape)
    if (onClick != null) {
        modifier = modifier.clickable(role = role, onClick = onClick)
    }
    return modifier
}

/**
 * App-wide atmospheric background: deep graphite/navy base, soft aurora orbs
 * (static RenderEffect blur on API 31+, gradient falloff on API 26–30) and a
 * barely-there grain. Put it behind the root content, e.g.
 * `LetheBackdrop { Scaffold(containerColor = Color.Transparent) { … } }`.
 */
@Composable
fun GlassBackground(modifier: Modifier = Modifier) {
    // Solid theme background. No gradient, aurora or grain.
    Box(modifier = modifier.fillMaxSize().background(LetheBg))
}

@Composable
private fun AuroraBlobs(modifier: Modifier = Modifier) {
    // Static RenderEffect blur where supported (API 31+). On API 26–30 the
    // radial gradients already have a soft falloff, so the look is preserved.
    val blurred = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        modifier.blur(radius = 56.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
    } else {
        modifier
    }
    Canvas(modifier = blurred) {
        val w = size.width
        val h = size.height
        // Blue aurora — upper right.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    LetheAuroraBlue.copy(alpha = 0.52f),
                    LetheAuroraBlue.copy(alpha = 0.17f),
                    Color.Transparent
                ),
                center = Offset(w * 0.92f, h * 0.06f),
                radius = w * 0.82f
            ),
            radius = w * 0.82f,
            center = Offset(w * 0.92f, h * 0.06f)
        )
        // Teal aurora — left, upper middle.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    LetheAuroraTeal.copy(alpha = 0.32f),
                    LetheAuroraTeal.copy(alpha = 0.09f),
                    Color.Transparent
                ),
                center = Offset(0f, h * 0.36f),
                radius = w * 0.72f
            ),
            radius = w * 0.72f,
            center = Offset(0f, h * 0.36f)
        )
        // Deep blue — lower right.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(LetheAuroraDeep.copy(alpha = 0.46f), Color.Transparent),
                center = Offset(w * 0.78f, h * 0.96f),
                radius = w * 0.85f
            ),
            radius = w * 0.85f,
            center = Offset(w * 0.78f, h * 0.96f)
        )
        // Warm ember — lower left, very low alpha.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(LetheAuroraWarm.copy(alpha = 0.20f), Color.Transparent),
                center = Offset(w * 0.02f, h * 0.98f),
                radius = w * 0.62f
            ),
            radius = w * 0.62f,
            center = Offset(w * 0.02f, h * 0.98f)
        )
    }
}

@Composable
private fun GrainOverlay(modifier: Modifier = Modifier) {
    val points = remember {
        val random = Random(20270102)
        List(480) { Offset(random.nextFloat(), random.nextFloat()) }
    }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        points.forEach { p ->
            drawCircle(
                color = Color.White.copy(alpha = 0.032f),
                radius = 0.8f,
                center = Offset(p.x * w, p.y * h)
            )
        }
    }
}

/** Background + content in one call. Content is laid out above the backdrop. */
@Composable
fun LetheBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(modifier = modifier.fillMaxSize()) {
        GlassBackground(Modifier.matchParentSize())
        content()
    }
}

/**
 * New-generation glass panel. [LetheCard] is the compatibility wrapper around
 * the same surface; use this directly when a larger radius or a tinted /
 * sheened panel is wanted.
 */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = LetheShapePanel,
    tint: Color = Color.Transparent,
    borderTint: Color? = null,
    sheen: Color = Color.Transparent,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(22.dp),
    elevation: Dp = 24.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassSurface(
                shape = shape,
                tint = tint,
                borderTint = borderTint,
                sheen = sheen,
                onClick = onClick,
                elevation = elevation
            )
            .padding(contentPadding),
        content = content
    )
}

// ===========================================================================
// Compatibility components (same names and parameters as before)
// ===========================================================================

@Composable
fun LetheCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    containerColor: Color = Color.Transparent,
    borderColor: Color = Color.Transparent,
    content: @Composable ColumnScope.() -> Unit
) {
    // Older call sites pass an opaque surface token to mean "the normal card"
    // and translucent colours for status cards. Opaque dark tokens map to the
    // plain glass surface; everything else becomes a tint over the glass.
    val tint = if (
        containerColor == LetheSurface ||
        containerColor == LetheSurfaceHigh ||
        containerColor == LetheSurfaceHighest
    ) {
        Color.Transparent
    } else {
        containerColor
    }
    val plainOutline = LetheOutline == borderColor ||
        borderColor == LetheOutline.copy(alpha = 0.65f) ||
        borderColor == LetheOutline.copy(alpha = 0.5f)
    val borderTint = borderColor.takeIf { it.alpha > 0.001f && !plainOutline }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassSurface(
                shape = LetheShapeCard,
                tint = tint,
                borderTint = borderTint,
                onClick = onClick
            )
            .padding(contentPadding),
        content = content
    )
}

/** Small section eyebrow — sentence case, soft blue, no forced uppercase. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.5.sp
        ),
        color = LetheAccent,
        modifier = modifier
    )
}

@Composable
fun StatusChip(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    val shape = LetheShapePill
    Row(
        modifier = modifier
            .clip(shape)
            .background(color.copy(alpha = 0.13f), shape)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(color.copy(alpha = 0.42f), color.copy(alpha = 0.16f))
                ),
                shape = shape
            )
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(13.dp))
        }
        Text(
            text = text,
            color = color,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/** Horizontally scrollable row of chips; keeps long chip sets from clipping. */
@Composable
fun ChipRow(
    modifier: Modifier = Modifier,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(8.dp),
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = horizontalArrangement,
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
fun InfoRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    mono: Boolean = false,
    valueColor: Color = LetheText,
    labelWidth: Dp = 108.dp
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = LetheMuted,
            modifier = Modifier.width(labelWidth).padding(top = 1.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = value,
            style = if (mono) {
                MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    letterSpacing = 0.1.sp
                )
            } else {
                MaterialTheme.typography.bodyMedium
            },
            color = valueColor,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * The ring mark: a thin blue→teal ring with a frosted inner disc, a fine
 * tick ring at larger sizes and a single warm bead. It reads as an identity,
 * not a vault. Kept deliberately quiet — no neon halo.
 */
@Composable
fun RingMark(
    modifier: Modifier = Modifier,
    size: Dp = 132.dp,
    accent: Color = LetheBlue,
    secondary: Color = LetheTeal,
    bead: Color = LetheAmber
) {
    Canvas(modifier = modifier.size(size)) {
        val d = this.size.minDimension
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        val r = d / 2f - d * 0.085f
        val stroke = (d * 0.048f).coerceAtLeast(1.8f)

        // Soft ambient halo.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    accent.copy(alpha = 0.20f),
                    secondary.copy(alpha = 0.05f),
                    Color.Transparent
                ),
                center = c,
                radius = d * 0.56f
            ),
            radius = d * 0.56f,
            center = c
        )

        // Frosted inner disc.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.15f),
                    Color.White.copy(alpha = 0.035f),
                    Color.Transparent
                ),
                center = Offset(c.x - r * 0.25f, c.y - r * 0.35f),
                radius = r * 1.2f
            ),
            radius = r - stroke * 0.5f,
            center = c
        )

        // Main ring: blue → teal → blue, with round caps.
        drawArc(
            brush = Brush.linearGradient(
                colors = listOf(accent, secondary, accent),
                start = Offset(c.x - r, c.y - r),
                end = Offset(c.x + r, c.y + r)
            ),
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(c.x - r, c.y - r),
            size = Size(r * 2f, r * 2f),
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )

        // Inner hairline.
        drawCircle(
            color = Color.White.copy(alpha = 0.15f),
            radius = r * 0.70f,
            center = c,
            style = Stroke(width = (d * 0.008f).coerceAtLeast(1f))
        )

        // Tick ring only at larger sizes, so the 32dp mark stays clean.
        if (d >= 170f) {
            val ticks = 48
            val tickWidth = (d * 0.007f).coerceAtLeast(1f)
            for (i in 0 until ticks) {
                val major = i % 4 == 0
                val angle = Math.toRadians(i * (360.0 / ticks) - 90.0)
                val inner = r * if (major) 0.785f else 0.815f
                val outer = r * 0.86f
                drawLine(
                    color = Color.White.copy(alpha = if (major) 0.30f else 0.15f),
                    start = Offset(
                        c.x + (inner * cos(angle)).toFloat(),
                        c.y + (inner * sin(angle)).toFloat()
                    ),
                    end = Offset(
                        c.x + (outer * cos(angle)).toFloat(),
                        c.y + (outer * sin(angle)).toFloat()
                    ),
                    strokeWidth = tickWidth,
                    cap = StrokeCap.Round
                )
            }
        }

        // Single warm bead on the ring.
        val beadAngle = Math.toRadians(-38.0)
        val beadCenter = Offset(
            c.x + r * 0.94f * cos(beadAngle).toFloat(),
            c.y + r * 0.94f * sin(beadAngle).toFloat()
        )
        drawCircle(color = bead.copy(alpha = 0.28f), radius = stroke * 1.55f, center = beadCenter)
        drawCircle(color = bead, radius = stroke * 0.46f, center = beadCenter)
        drawCircle(
            color = Color.White.copy(alpha = 0.85f),
            radius = stroke * 0.16f,
            center = Offset(beadCenter.x - stroke * 0.14f, beadCenter.y - stroke * 0.16f)
        )
    }
}

@Composable
fun ChoiceChip(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = LetheShapePill
    val fill = if (selected) {
        Brush.verticalGradient(listOf(LetheSelectedTop, LetheSelectedBottom))
    } else {
        Brush.verticalGradient(listOf(LetheChipTop, LetheChipBottom))
    }
    val edge = if (selected) {
        Brush.verticalGradient(listOf(LetheSelectedTop, LetheSelectedBottom))
    } else {
        Brush.verticalGradient(listOf(LetheChipBorderTop, LetheChipBorderBottom))
    }
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(fill, shape)
            .border(1.dp, edge, shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (selected) LetheSelectedText else LetheText,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun MonoBlock(
    text: String,
    modifier: Modifier = Modifier,
    maxHeight: Dp? = null,
    textColor: Color = LetheText
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(LetheWell, shape)
            .border(1.dp, LetheGlassBorderSoft, shape)
            .then(
                if (maxHeight != null) {
                    Modifier.heightIn(max = maxHeight).verticalScroll(rememberScrollState())
                } else {
                    Modifier
                }
            )
            .padding(14.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 11.5.sp,
                lineHeight = 17.sp,
                letterSpacing = 0.2.sp
            ),
            color = textColor
        )
    }
}

@Composable
fun KeyValueLine(
    icon: ImageVector?,
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    tint: Color = LetheTeal,
    trailing: String? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (icon != null) {
            val iconShape = RoundedCornerShape(13.dp)
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(iconShape)
                    .background(tint.copy(alpha = 0.14f), iconShape)
                    .border(1.dp, tint.copy(alpha = 0.22f), iconShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = LetheText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            Text(trailing, style = MaterialTheme.typography.labelMedium, color = tint)
        }
    }
}

/** Centered hairline used to separate rows inside a glass panel. */
@Composable
fun GradientRule(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(
                Brush.horizontalGradient(
                    listOf(
                        Color.Transparent,
                        LetheGlassBorderTop,
                        Color.Transparent
                    )
                )
            )
    )
}

// ===========================================================================
// Liquid Glass components
// ===========================================================================

enum class PillButtonStyle {
    /** Bright white glass pill — the single primary action on a screen. */
    Primary,

    /** Soft blue tinted pill — a secondary emphasis. */
    Tinted,

    /** Translucent glass pill — secondary actions. */
    Glass,

    /** Coral-tinted glass pill — destructive actions. */
    Destructive
}

/**
 * Pill action with a press scale. Uses a 52dp minimum height by default and
 * stays at least 48dp tall when [minHeight] is lowered by a caller.
 */
@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    enabled: Boolean = true,
    style: PillButtonStyle = PillButtonStyle.Primary,
    loading: Boolean = false,
    minHeight: Dp = 52.dp,
    horizontalPadding: Dp = 22.dp
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.975f else 1f,
        label = "pillPress"
    )
    val shape = LetheShapePill
    val contentColor = when (style) {
        PillButtonStyle.Primary -> LethePrimaryText
        PillButtonStyle.Tinted -> LetheTintedText
        PillButtonStyle.Glass -> LetheGlassButtonText
        PillButtonStyle.Destructive -> LetheDestructiveText
    }
    val fill = when (style) {
        PillButtonStyle.Primary -> Brush.verticalGradient(listOf(LethePrimaryTop, LethePrimaryBottom))
        PillButtonStyle.Tinted -> Brush.verticalGradient(listOf(LetheTintedTop, LetheTintedBottom))
        PillButtonStyle.Glass -> Brush.verticalGradient(
            listOf(LetheGlassButtonTop, LetheGlassButtonBottom)
        )
        PillButtonStyle.Destructive -> Brush.verticalGradient(
            listOf(LetheDestructiveTop, LetheDestructiveBottom)
        )
    }
    val edge = when (style) {
        PillButtonStyle.Primary -> Brush.verticalGradient(
            listOf(LetheGlassBorderTop, LetheGlassBorderBottom)
        )
        PillButtonStyle.Tinted -> Brush.verticalGradient(
            listOf(LetheGlassBorderMid, LetheGlassBorderBottom)
        )
        PillButtonStyle.Glass -> Brush.verticalGradient(
            listOf(LetheGlassBorderTop, LetheGlassBorderMid)
        )
        PillButtonStyle.Destructive -> Brush.verticalGradient(
            listOf(LetheDestructiveTop, LetheDestructiveBottom)
        )
    }
    val shadowElevation = if (style == PillButtonStyle.Glass) 0.dp else 14.dp
    Box(
        modifier = modifier
            .height(minHeight)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled || loading) 1f else 0.42f
            }
            .then(
                if (shadowElevation > 0.dp) {
                    Modifier.shadow(
                        elevation = shadowElevation,
                        shape = shape,
                        clip = false,
                        ambientColor = LetheGlassShadow,
                        spotColor = LetheGlassShadow
                    )
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .background(fill, shape)
            .border(1.dp, edge, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled && !loading,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = horizontalPadding),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = contentColor,
                    strokeWidth = 2.dp
                )
                Spacer(Modifier.width(10.dp))
            } else if (icon != null) {
                Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(9.dp))
            }
            Text(
                text = text,
                color = contentColor,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (trailingIcon != null) {
                Spacer(Modifier.width(7.dp))
                Icon(trailingIcon, contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** Convenience alias for a glass-styled [PillButton]. */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    style: PillButtonStyle = PillButtonStyle.Glass,
    loading: Boolean = false
) {
    PillButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        icon = icon,
        enabled = enabled,
        style = style,
        loading = loading
    )
}

/** Circular frosted icon button (48dp touch target). */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LetheText,
    size: Dp = 48.dp,
    enabled: Boolean = true
) {
    val shape = CircleShape
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(LetheGlassButtonTop, LetheGlassButtonBottom)
                ),
                shape
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(LetheGlassBorderTop, LetheGlassBorderMid)
                ),
                shape = shape
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else tint.copy(alpha = 0.4f),
            modifier = Modifier.size(size * 0.44f)
        )
    }
}

/**
 * Large-title screen header: optional eyebrow, display-size title, optional
 * supporting copy and optional trailing content (e.g. a settings button).
 */
@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    subtitle: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Column(modifier = Modifier.weight(1f)) {
            if (!eyebrow.isNullOrBlank()) {
                SectionLabel(eyebrow)
                Spacer(Modifier.height(6.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.displaySmall,
                color = LetheText
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LetheMuted,
                    lineHeight = 21.sp
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

/** Compact glass top bar with optional back button and trailing actions. */
@Composable
fun GlassTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            GlassIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                onClick = onBack,
                tint = LetheText
            )
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = LetheText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

data class GlassNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

/**
 * Floating glass bottom navigation. The selected tab gets a translucent white
 * pill and a soft blue icon/label; unselected tabs stay muted.
 */
@Composable
fun GlassNavBar(
    items: List<GlassNavItem>,
    selectedRoute: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(34.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .glassSurface(
                shape = shape,
                tint = LetheNavTint,
                elevation = 26.dp
            )
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { item ->
            val selected = item.route == selectedRoute
            val itemShape = RoundedCornerShape(26.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
                    .clip(itemShape)
                    .then(
                        if (selected) {
                            Modifier
                                .background(
                                    Brush.verticalGradient(
                                        listOf(LetheNavSelectedTop, LetheNavSelectedBottom)
                                    ),
                                    itemShape
                                )
                                .border(1.dp, LetheNavSelectedBorder, itemShape)
                        } else {
                            Modifier
                        }
                    )
                    .clickable(role = Role.Tab) { onSelect(item.route) }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = item.label,
                    tint = if (selected) LetheNavSelectedText else LetheMuted,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) LetheNavSelectedText else LetheMuted,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Inline tinted notice (amber caution, rose error, teal success, blue info)
 * used for status explanations inside a screen. Sits on the backdrop like a
 * small glass strip rather than a full card.
 */
@Composable
fun GlassNotice(
    text: String,
    tint: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    title: String? = null
) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tint.copy(alpha = 0.10f), shape)
            .border(1.dp, tint.copy(alpha = 0.28f), shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            if (!title.isNullOrBlank()) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = LetheText)
                Spacer(Modifier.height(2.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = LetheText.copy(alpha = 0.88f),
                lineHeight = 18.sp
            )
        }
    }
}

/** Shared glass-styled confirmation dialog. */
@Composable
fun LetheDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String = "Cancel",
    confirmColor: Color = LetheBlue
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = LetheSurfaceHigh,
        titleContentColor = LetheText,
        textContentColor = LetheMuted,
        title = {
            Text(title, style = MaterialTheme.typography.titleLarge, color = LetheText)
        },
        text = {
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = LetheMuted,
                lineHeight = 21.sp
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmLabel, color = confirmColor, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(dismissLabel, color = LetheText)
            }
        }
    )
}

/** Shared colours for outlined text fields on glass. */
@Composable
fun letheTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = LetheText,
    unfocusedTextColor = LetheText,
    disabledTextColor = LetheMuted.copy(alpha = 0.55f),
    focusedContainerColor = LetheChipTop,
    unfocusedContainerColor = LetheChipBottom,
    disabledContainerColor = LetheChipBottom.copy(alpha = 0.5f),
    cursorColor = LetheBlue,
    errorCursorColor = LetheRose,
    focusedBorderColor = LetheBlue.copy(alpha = 0.85f),
    unfocusedBorderColor = LetheChipBorderTop,
    disabledBorderColor = LetheChipBorderBottom,
    errorBorderColor = LetheRose,
    focusedLabelColor = LetheBlue,
    unfocusedLabelColor = LetheMuted,
    disabledLabelColor = LetheMuted.copy(alpha = 0.5f),
    errorLabelColor = LetheRose,
    focusedPlaceholderColor = LetheMuted,
    unfocusedPlaceholderColor = LetheMuted,
    focusedSupportingTextColor = LetheMuted,
    unfocusedSupportingTextColor = LetheMuted,
    errorSupportingTextColor = LetheRose,
    errorTextColor = LetheText,
    errorContainerColor = LetheChipBottom
)
