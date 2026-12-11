package com.h4control.ui

import androidx.compose.material3.MotionScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import kotlin.math.roundToInt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The accent colour the app ships with (the original amber look). */
val DefaultAccent = Color(0xFFFACC15)

/**
 * Accent colours offered on the setup page. The first one is the default.
 */
val AccentPresets: List<Pair<String, Color>> = listOf(
    "Amber" to DefaultAccent,
    "Orange" to Color(0xFFFF8A1F),
    "Red" to Color(0xFFFF4D4D),
    "Pink" to Color(0xFFFF5FA2),
    "Purple" to Color(0xFFB57BFF),
    "Blue" to Color(0xFF4DA3FF),
    "Cyan" to Color(0xFF22D3EE),
    "Green" to Color(0xFF4ADE80),
    "White" to Color(0xFFE5E7EB),
)

/**
 * Holds the current accent colour and the Material 3 colour scheme generated from it.
 * Snapshot state, so every composable (and draw block) that reads a colour updates when the
 * user picks another accent.
 */
object BeamColors {
    var accent by mutableStateOf(DefaultAccent)
    val scheme: ColorScheme by derivedStateOf { beamDarkScheme(accent) }
    /** Dark accent-tinted fill for selected / busy items (was the fixed 0xFF221D0B). */
    val accentDim: Color by derivedStateOf { lerp(NEUTRAL_BG, accent, 0.11f) }
}

private val NEUTRAL_BG = Color(0xFF0A0A0C)
private val NEUTRAL_LOWEST = Color(0xFF050506)
private val NEUTRAL_LOW = Color(0xFF0F0F12)
private val NEUTRAL_CONTAINER = Color(0xFF141418)
private val NEUTRAL_HIGH = Color(0xFF1C1C22)
private val NEUTRAL_HIGHEST = Color(0xFF26262D)
private val NEUTRAL_BRIGHT = Color(0xFF2E2E36)
private val ON_SURFACE = Color(0xFFF8FAFC)
private val ON_SURFACE_VARIANT = Color(0xFF8B93A1)
private val OUTLINE = Color(0xFF5A6170)
private val OUTLINE_VARIANT = Color(0xFF2A2A33)
private val INFO_BLUE = Color(0xFF7DB7FF)
private val ERROR = Color(0xFFEF4444)

/** Black or white, whichever reads better on [bg]. */
fun contentColorOn(bg: Color): Color = if (bg.luminance() > 0.36f) Color.Black else Color.White

/**
 * Dark Material 3 colour scheme built around [accent]. The accent itself is the primary colour
 * (so the default keeps the exact amber look); containers are accent tints over the neutral
 * near-black surfaces, which stay neutral so lamp colours on screen stay true.
 */
fun beamDarkScheme(accent: Color): ColorScheme {
    val onAccent = contentColorOn(accent)
    return darkColorScheme(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = lerp(NEUTRAL_BG, accent, 0.28f),
        onPrimaryContainer = lerp(accent, Color.White, 0.55f),
        inversePrimary = lerp(accent, Color.Black, 0.45f),
        secondary = lerp(accent, ON_SURFACE_VARIANT, 0.55f),
        onSecondary = Color.Black,
        secondaryContainer = lerp(NEUTRAL_HIGH, accent, 0.18f),
        onSecondaryContainer = lerp(accent, Color.White, 0.7f),
        tertiary = INFO_BLUE,
        onTertiary = Color.Black,
        tertiaryContainer = lerp(NEUTRAL_HIGH, INFO_BLUE, 0.22f),
        onTertiaryContainer = lerp(INFO_BLUE, Color.White, 0.6f),
        background = NEUTRAL_BG,
        onBackground = ON_SURFACE,
        surface = NEUTRAL_BG,
        onSurface = ON_SURFACE,
        surfaceVariant = NEUTRAL_HIGH,
        onSurfaceVariant = ON_SURFACE_VARIANT,
        surfaceTint = accent,
        inverseSurface = ON_SURFACE,
        inverseOnSurface = NEUTRAL_BG,
        error = ERROR,
        onError = Color.White,
        errorContainer = Color(0xFF3A1010),
        onErrorContainer = Color(0xFFFFB4AB),
        outline = OUTLINE,
        outlineVariant = OUTLINE_VARIANT,
        scrim = Color.Black,
        surfaceBright = NEUTRAL_BRIGHT,
        surfaceDim = NEUTRAL_BG,
        surfaceContainerLowest = NEUTRAL_LOWEST,
        surfaceContainerLow = NEUTRAL_LOW,
        surfaceContainer = NEUTRAL_CONTAINER,
        surfaceContainerHigh = NEUTRAL_HIGH,
        surfaceContainerHighest = NEUTRAL_HIGHEST,
    )
}

/**
 * Short names for the Material 3 colour roles used all over the UI. They read the live scheme
 * (see [BeamColors]), so they follow the accent the user picked.
 */
object H4 {
    val Bg: Color get() = BeamColors.scheme.background
    val Surface: Color get() = BeamColors.scheme.surfaceContainer
    val Surface2: Color get() = BeamColors.scheme.surfaceContainerHigh
    val Border: Color get() = BeamColors.scheme.outlineVariant
    val Text: Color get() = BeamColors.scheme.onSurface
    val Muted: Color get() = BeamColors.scheme.onSurfaceVariant
    /** The user's accent colour (Material 3 primary). Amber by default. */
    val Accent: Color get() = BeamColors.scheme.primary
    /** Text / icons on top of [Accent]. */
    val OnAccent: Color get() = BeamColors.scheme.onPrimary
    val AccentDim: Color get() = BeamColors.accentDim
    val Red: Color get() = BeamColors.scheme.error
    val Green = Color(0xFF22C55E)
    /** "Busy / connecting" status colour. Fixed, does not follow the accent. */
    val Warn = Color(0xFFFACC15)

    /** Real lamp colours: 3000K yellow and 6000K cool white. Never follow the accent. */
    val Lamp = Color(0xFFFACC15)
    val LampDim = Color(0xFF221D0B)
    val CoolWhite = Color(0xFFEAF2FF)

    /** Label-large in on-surface-variant (small captions above values). */
    val Label: TextStyle get() = BeamTypography.labelLarge.copy(color = Muted)
}

/** 0 = 3000K amber … 100 = 6000K cool white. */
fun lampColor(colorValue: Float): Color = lerp(H4.Lamp, H4.CoolWhite, (colorValue / 100f).coerceIn(0f, 1f))

/** Colour value → nominal kelvin: 0 = 3000K, 50 = 4300K, 100 = 6000K, linear in between. Rounded to 100K. */
fun kelvinOf(colorValue: Float): Int {
    val v = colorValue.coerceIn(0f, 100f)
    val k = if (v <= 50f) 3000f + v / 50f * 1300f else 4300f + (v - 50f) / 50f * 1700f
    return (k / 100f).roundToInt() * 100
}

fun colorLabel(colorValue: Float): String = when (colorValue.roundToInt()) {
    100 -> "6000K cool white"
    50 -> "4300K mix"
    0 -> "3000K yellow"
    else -> "${kelvinOf(colorValue)}K"
}

/** Material 3 type scale (Roboto, the Android default) and shape scale used by the app. */
val BeamTypography = Typography()
val BeamShapes = Shapes(
    extraSmall = RoundedCornerShape(Corner.XS),
    small = RoundedCornerShape(Corner.S),
    medium = RoundedCornerShape(Corner.M),
    large = RoundedCornerShape(Corner.L),
    extraLarge = RoundedCornerShape(Corner.XL),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun H4Theme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BeamColors.scheme,
        typography = BeamTypography,
        shapes = BeamShapes,
        motionScheme = MotionScheme.expressive(),
        content = content,
    )
}

@Composable
fun Dot(color: Color, size: Dp = 9.dp) =
    Box(Modifier.size(size).clip(CircleShape).background(color))

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) =
    Text(text, style = H4.Label, modifier = modifier)

/**
 * Material 3 filled tile: surface-container-high fill, no outline at rest, a 2 dp outline when
 * [selected]. Modifier-based so tiles keep their own press / hold gestures.
 */
fun Modifier.card(
    selected: Boolean = false,
    radius: Dp = Corner.L,
    fill: Color = H4.Surface2,
    borderColor: Color = if (selected) H4.Accent else Color.Transparent,
): Modifier {
    val shape = RoundedCornerShape(radius)
    val base = this.clip(shape).background(fill)
    return if (borderColor.alpha > 0f) base.border(BorderStroke(if (selected) 2.dp else 1.dp, borderColor), shape) else base
}

@Composable
fun Pill(
    modifier: Modifier = Modifier,
    border: Color = H4.Border,
    fill: Color = H4.Surface,
    content: @Composable () -> Unit,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(fill)
            .border(1.dp, border, RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}


/**
 * Headlight glyph from the designs: a dome with four beam lines.
 * @param beamsRight true = dome on the left, light shining to the right.
 */
@Composable
fun HeadlightIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    beamsRight: Boolean = true,
    beamColor: Color = tint,
    glow: Float = 0f,
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        scale(if (beamsRight) 1f else -1f, 1f) {
            if (glow > 0f) {
                drawCircle(
                    Brush.radialGradient(
                        listOf(tint.copy(alpha = 0.45f * glow), Color.Transparent),
                        center = Offset(w * 0.32f, h / 2), radius = w * 0.7f,
                    ),
                    radius = w * 0.7f, center = Offset(w * 0.32f, h / 2),
                )
            }
            val r = h * 0.42f
            // dome: left half of an ellipse, flat side facing the beams
            drawArc(
                color = tint, startAngle = 90f, sweepAngle = 180f, useCenter = true,
                topLeft = Offset(w * 0.42f - r, h / 2 - r), size = Size(r * 2, r * 2),
            )
            val x0 = w * 0.55f
            val x1 = w * 0.95f
            val ys = listOf(-0.30f, -0.10f, 0.10f, 0.30f)
            val spread = listOf(-0.06f, -0.02f, 0.02f, 0.06f)
            ys.forEachIndexed { i, y ->
                drawLine(
                    beamColor,
                    Offset(x0, h / 2 + y * h),
                    Offset(x1, h / 2 + (y + spread[i]) * h),
                    strokeWidth = h * 0.07f,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

/** Power symbol drawn as vectors (the ⏻ glyph is missing from many phone fonts). */
@Composable
fun PowerIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stroke = size.minDimension * 0.12f
        val inset = stroke / 2 + size.minDimension * 0.08f
        drawArc(
            color = tint, startAngle = -60f, sweepAngle = 300f, useCenter = false,
            topLeft = Offset(inset, inset), size = Size(size.width - 2 * inset, size.height - 2 * inset),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawLine(
            tint, Offset(size.width / 2, size.height * 0.06f), Offset(size.width / 2, size.height * 0.48f),
            strokeWidth = stroke, cap = StrokeCap.Round,
        )
    }
}
