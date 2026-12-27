package com.h4control.ui

import com.h4control.data.ThemeMode
import androidx.compose.ui.graphics.Shape
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.h4control.ble.kelvinOf
import kotlin.math.roundToInt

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
    /** The Theme setting. */
    var theme by mutableStateOf(ThemeMode.SYSTEM)

    /** The phone itself is in dark mode. */
    var phoneDark by mutableStateOf(true)

    /** The app shows its dark theme now. */
    val dark: Boolean by derivedStateOf {
        when (theme) {
            ThemeMode.SYSTEM -> phoneDark
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }
    }
    val scheme: ColorScheme by derivedStateOf { if (dark) beamDarkScheme(accent) else beamLightScheme(accent) }
    internal val extra: ExtraColors by derivedStateOf { if (dark) darkExtras(scheme) else lightExtras(scheme, accent) }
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

private val LIGHT_BG = Color(0xFFF8F8FB)
private val LIGHT_LOWEST = Color(0xFFFFFFFF)
private val LIGHT_LOW = Color(0xFFF2F2F6)
private val LIGHT_CONTAINER = Color(0xFFECEDF2)
private val LIGHT_HIGH = Color(0xFFE6E7ED)
private val LIGHT_HIGHEST = Color(0xFFDFE1E8)
private val LIGHT_DIM = Color(0xFFD9DAE1)
private val LIGHT_ON_SURFACE = Color(0xFF1A1B20)
private val LIGHT_ON_SURFACE_VARIANT = Color(0xFF4A4F5A)
private val LIGHT_OUTLINE = Color(0xFF747985)
private val LIGHT_OUTLINE_VARIANT = Color(0xFFC6C9D2)
private val LIGHT_INVERSE = Color(0xFF2F3036)
private val LIGHT_INFO_BLUE = Color(0xFF1F5FA8)
private val LIGHT_ERROR = Color(0xFFC62828)

private val LAMP_YELLOW = Color(0xFFFACC15)
private val LAMP_WHITE = Color(0xFFEAF2FF)

/** Every hue once around, for the custom colour swatch. */
internal val HueRing = listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
internal val OnHueRing = Color.White

/** Full-strength paint for shapes that only serve as a mask (tinted icons, painted slider tracks). */
internal val Opaque = Color.Black

/** Smoky white behind dark status bar icons, see StatusBarShade. */
internal val StatusBarSmoke = Color(0xFFDEDBD5)

/** What Android itself draws behind the navigation bar: only used before Android 10. */
internal val NavigationScrimLight = Color(0xE6FFFFFF)
internal val NavigationScrimDark = Color(0x801B1B1B)

/**
 * Black or white, whichever has the higher contrast on [bg]. Both are equal (4.6:1) at a luminance of
 * 0.179, so the red, pink, purple and blue accents get black text.
 */
fun contentColorOn(bg: Color): Color = if (bg.luminance() > 0.179f) Color.Black else Color.White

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
 * Light Material 3 colour scheme built around [accent]. A bright accent such as amber cannot be read as
 * text or a thin line on a light surface, so primary is the accent darkened until it can, and the plain
 * text colour for yellow and orange (owner 2026-12-27: no brown). Filled buttons, chosen items, lines and
 * sliders keep the accent itself: [H4.AccentFill].
 */
fun beamLightScheme(accent: Color): ColorScheme {
    val primary = if (turnsBrown(accent)) LIGHT_ON_SURFACE else readableOn(LIGHT_HIGHEST, accent)
    return lightColorScheme(
        primary = primary,
        onPrimary = contentColorOn(primary),
        primaryContainer = tonal(accent, 0.5f),
        onPrimaryContainer = lerp(primary, Color.Black, 0.5f),
        inversePrimary = accent,
        secondary = lerp(primary, LIGHT_ON_SURFACE_VARIANT, 0.55f),
        onSecondary = Color.White,
        secondaryContainer = tonal(accent, 0.4f),
        onSecondaryContainer = lerp(primary, Color.Black, 0.55f),
        tertiary = LIGHT_INFO_BLUE,
        onTertiary = Color.White,
        tertiaryContainer = lerp(LIGHT_HIGH, INFO_BLUE, 0.4f),
        onTertiaryContainer = lerp(LIGHT_INFO_BLUE, Color.Black, 0.5f),
        background = LIGHT_BG,
        onBackground = LIGHT_ON_SURFACE,
        surface = LIGHT_BG,
        onSurface = LIGHT_ON_SURFACE,
        surfaceVariant = LIGHT_HIGH,
        onSurfaceVariant = LIGHT_ON_SURFACE_VARIANT,
        surfaceTint = primary,
        inverseSurface = LIGHT_INVERSE,
        inverseOnSurface = LIGHT_LOW,
        error = LIGHT_ERROR,
        onError = Color.White,
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF5F0F0F),
        outline = LIGHT_OUTLINE,
        outlineVariant = LIGHT_OUTLINE_VARIANT,
        scrim = Color.Black,
        surfaceBright = LIGHT_LOWEST,
        surfaceDim = LIGHT_DIM,
        surfaceContainerLowest = LIGHT_LOWEST,
        surfaceContainerLow = LIGHT_LOW,
        surfaceContainer = LIGHT_CONTAINER,
        surfaceContainerHigh = LIGHT_HIGH,
        surfaceContainerHighest = LIGHT_HIGHEST,
    )
}

/** WCAG contrast between two opaque colours, 1..21. */
internal fun contrast(a: Color, b: Color): Float {
    val (x, y) = a.luminance() + 0.05f to b.luminance() + 0.05f
    return maxOf(x, y) / minOf(x, y)
}

/** [color], darkened only as far as text on the light [surface] needs (4.5:1). */
internal fun readableOn(surface: Color, color: Color): Color {
    var c = color
    while (contrast(c, surface) < 4.5f) c = lerp(c, Color.Black, 0.02f)
    return c
}

/** Yellow to orange: dark enough to read, these are only brown or olive. */
private fun turnsBrown(c: Color): Boolean =
    c.red > 0.7f && c.green in 0.5f * c.red..1.1f * c.red && c.blue < 0.5f * c.red

/**
 * Light theme: a soft tint of [accent], the second colour next to the accent itself. Mixed with white, because
 * the cool grey of the surfaces makes yellow look dirty. A pale accent has no tint, so it gets a plain grey.
 */
private fun tonal(accent: Color, strength: Float): Color =
    if (isPale(accent)) LIGHT_DIM else lerp(Color.White, accent, strength)

/** A pale or grey accent: as a fill it would disappear between the light surfaces. */
private fun isPale(c: Color): Boolean {
    val max = maxOf(c.red, c.green, c.blue)
    return c.luminance() > 0.3f && max - minOf(c.red, c.green, c.blue) < 0.3f * max
}

/** Colours that Material 3 has no role for, per theme. Add a new one here, for both themes. */
internal class ExtraColors(
    val green: Color,
    val warn: Color,
    /** Text next to a [warn] dot. */
    val warnText: Color,
    val accentFill: Color,
    val snackbar: Color,
    val onSnackbar: Color,
    val snackbarAction: Color,
    /** Pill behind the lamp dots of a preview. Transparent = none. */
    val lampPill: Color,
    /** Empty part of a bar of lamp light, null = a surface role. */
    val lampTrack: Color?,
    /** Thin line around lamp light and around a lit bulb. Transparent = none. */
    val lampLine: Color,
    val bulbLine: Color,
    val lampOff: Color,
    val lampOffEdge: Color,
    /** Struck-through bulb of a lamp without light, and of a place without a lamp. */
    val lampOffIcon: Color,
    val lampOffIconFaint: Color,
    /** Lamp light as a thin icon on a surface. */
    val yellowInk: Color,
    val whiteInk: Color,
    /** Lamp light as the fill of a tile. */
    val yellowTile: Color,
    /** The middle between yellow and white, null = plainly in between. */
    val mixTile: Color?,
    val whiteTile: Color,
    /** White light as the fill of something small (preset, dot): paler than a tile. */
    val whiteFill: Color,
)

private fun darkExtras(s: ColorScheme) = ExtraColors(
    green = Color(0xFF22C55E),
    warn = Color(0xFFFACC15),
    warnText = Color(0xFFFACC15),
    accentFill = s.primary,
    snackbar = s.surfaceBright,
    onSnackbar = s.onSurface,
    snackbarAction = s.primary,
    lampPill = Color.Transparent,
    lampTrack = null,
    lampLine = Color.Transparent,
    bulbLine = Color.Transparent,
    lampOff = s.surfaceContainerHigh,
    lampOffEdge = s.outlineVariant,
    lampOffIcon = s.onSurfaceVariant.copy(alpha = 0.7f),
    lampOffIconFaint = s.onSurfaceVariant.copy(alpha = 0.3f),
    yellowInk = LAMP_YELLOW,
    whiteInk = LAMP_WHITE,
    yellowTile = LAMP_YELLOW,
    mixTile = null,
    whiteTile = LAMP_WHITE,
    whiteFill = LAMP_WHITE,
)

/** What a filled button gets when [accent] is picked: a pale one turns dark in the light theme. */
internal fun accentFillOf(accent: Color): Color =
    if (!BeamColors.dark && isPale(accent)) readableOn(LIGHT_HIGHEST, accent) else accent

private fun lightExtras(s: ColorScheme, accent: Color) = ExtraColors(
    green = Color(0xFF15803D),
    warn = Color(0xFFF26A00),
    warnText = s.onSurfaceVariant,
    accentFill = if (isPale(accent)) s.primary else accent,
    snackbar = s.inverseSurface,
    onSnackbar = s.inverseOnSurface,
    snackbarAction = s.inversePrimary,
    lampPill = Color(0xFF9DA2AF),
    lampTrack = Color(0xFFC0C4CE),
    lampLine = LIGHT_OUTLINE,
    bulbLine = s.onSurface,
    lampOff = Color(0xFFC0C4CE),
    lampOffEdge = Color(0xFFCDD0D9),
    // Solid: see-through grey turns beige on a yellow tile.
    lampOffIcon = Color(0xFF7A7F8A),
    lampOffIconFaint = Color(0xFFB5B9C2),
    yellowInk = s.onSurface,
    whiteInk = Color(0xFF4A6FAE),
    yellowTile = LAMP_YELLOW,
    mixTile = Color(0xFFFFDF7A),
    whiteTile = Color(0xFF97BAF5),
    whiteFill = Color(0xFFC6D9FD),
)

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
    val Red: Color get() = BeamColors.scheme.error
    val Green: Color get() = BeamColors.extra.green
    /** "Busy / connecting" status colour. Fixed, does not follow the accent. Dots only: text is [WarnText]. */
    val Warn: Color get() = BeamColors.extra.warn
    val WarnText: Color get() = BeamColors.extra.warnText

    /** Real lamp colours: 3000K yellow and 6000K cool white. Never follow the accent. */
    val Lamp = LAMP_YELLOW
    val CoolWhite = LAMP_WHITE

    /** Fill of a filled button or a chosen / running item, and what is on it. */
    val AccentFill: Color get() = BeamColors.extra.accentFill
    val OnAccentFill: Color get() = contentColorOn(AccentFill)

    val Snackbar: Color get() = BeamColors.extra.snackbar
    val OnSnackbar: Color get() = BeamColors.extra.onSnackbar
    val SnackbarAction: Color get() = BeamColors.extra.snackbarAction

    // Lamp light on screen. Yellow and white hardly show on a light surface: there they get a thin line,
    // a grey pill (previews) or a tint that starts from white. The dark theme needs none of it.
    /** The pill behind the dots of a preview, transparent in the dark theme. */
    val LampPill: Color get() = BeamColors.extra.lampPill
    /** Empty part of a bar of lamp light: [dark] (a surface role) in the dark theme. */
    fun lampTrack(dark: Color): Color = BeamColors.extra.lampTrack ?: dark
    /** See [lampEdge]. */
    val LampLine: Color get() = BeamColors.extra.lampLine
    /** Line around a lit bulb, the colour of the text; transparent in the dark theme. */
    val BulbLine: Color get() = BeamColors.extra.bulbLine
    /** White light at 100% as a fill without a line: the blue tint of a lit preset in the light theme. */
    val WhiteFill: Color get() = BeamColors.extra.whiteFill
    /** Lamp light at full strength as a fill, white in [WhiteFill]. */
    fun lampSolid(colorValue: Float): Color =
        BeamColors.extra.run { lampScale(colorValue, yellowTile, mixTile, whiteFill) }
    /** White to yellow, for the colour slider. */
    val lampRange: Array<Pair<Float, Color>>
        get() = (if (BeamColors.dark) listOf(100f, 50f, 0f) else List(33) { 100f - it * 3.125f })
            .map { 1f - it / 100f to lampSolid(it) }.toTypedArray()
    /** Text on full lamp light. */
    val OnLamp = Color.Black
    /** The weak end of a bar of lamp light. */
    fun lampFaint(lamp: Color): Color = if (BeamColors.dark) lamp.copy(alpha = 0.25f) else lerp(Color.White, lamp, 0.7f)

    /**
     * Fill in the colour of the light, [level] 0..1; at 0 it is [off]. In the light theme dimmer means a paler
     * tint: mixed with grey, yellow would turn brown.
     */
    fun lampFill(off: Color, colorValue: Float, level: Float): Color {
        if (BeamColors.dark) return lerp(off, lampColor(colorValue), level)
        return lerp(off, lerp(Color.White, lampSolid(colorValue), level), (level / 0.15f).coerceAtMost(1f))
    }
    /** A dot or bulb without light. */
    val LampOff: Color get() = BeamColors.extra.lampOff
    val LampOffEdge: Color get() = BeamColors.extra.lampOffEdge
    val LampOffIcon: Color get() = BeamColors.extra.lampOffIcon
    val LampOffIconFaint: Color get() = BeamColors.extra.lampOffIconFaint

    /** Lamp colour of an icon that sits right on a surface. */
    fun lampInk(colorValue: Float): Color =
        BeamColors.extra.run { lerp(yellowInk, whiteInk, (colorValue / 100f).coerceIn(0f, 1f)) }

    private fun lampTile(colorValue: Float, strength: Float): Color = lerp(
        if (BeamColors.dark) Surface2 else Color.White,
        BeamColors.extra.run { lampScale(colorValue, yellowTile, mixTile, whiteTile) },
        strength,
    )

    /** Tile of a selected lamp. [level] = its brightness 0..1, null = no light. */
    fun selectedLamp(colorValue: Float, level: Float?): Color = lampTile(
        colorValue,
        if (BeamColors.dark) { if (level != null) 0.18f + 0.17f * level else 0.12f }
        else { if (level != null) 0.35f + 0.25f * level else 0.3f },
    )

    /** A pad that gives light. */
    fun litPad(colorValue: Float): Color = lampTile(colorValue, if (BeamColors.dark) 0.45f else 0.8f)

    /** Label-large in on-surface-variant (small captions above values). */
    val Label: TextStyle get() = BeamTypography.labelLarge.copy(color = Muted)
}

/**
 * From [yellow] over [mix] to [white]. Straight from yellow to blue the middle would be khaki, so it stays a light
 * yellow for longer and then runs into a light blue; never through white (owner 2026-12-27). The steps join in one
 * smooth curve, without a visible edge anywhere.
 */
private fun lampScale(colorValue: Float, yellow: Color, mix: Color?, white: Color): Color {
    val v = colorValue.coerceIn(0f, 100f)
    if (mix == null) return lerp(yellow, white, v / 100f)
    return smoothColor(LAMP_STOPS, listOf(yellow, mix, LIGHT_MIDDLE, lerp(white, Color.White, 0.25f), white), v)
}

private val LAMP_STOPS = floatArrayOf(0f, 40f, 62f, 84f, 100f)
private val LIGHT_MIDDLE = Color(0xFFF9E9B0)

/** [colors] at the places [xs], joined by a curve that never overshoots (monotone cubic). */
private fun smoothColor(xs: FloatArray, colors: List<Color>, x: Float): Color {
    fun channel(of: (Color) -> Float): Float {
        val y = colors.map(of)
        val d = (0 until y.lastIndex).map { (y[it + 1] - y[it]) / (xs[it + 1] - xs[it]) }
        fun slope(i: Int): Float = when {
            i == 0 -> d.first()
            i == y.lastIndex -> d.last()
            d[i - 1] * d[i] <= 0f -> 0f
            else -> 2f * d[i - 1] * d[i] / (d[i - 1] + d[i])
        }
        val i = (0 until y.lastIndex).last { it == 0 || x >= xs[it] }
        val w = xs[i + 1] - xs[i]
        val t = (x - xs[i]) / w
        val u = 1f - t
        return (u * u * (1f + 2f * t) * y[i] + t * u * u * w * slope(i) +
            t * t * (3f - 2f * t) * y[i + 1] - t * t * u * w * slope(i + 1)).coerceIn(0f, 1f)
    }
    return Color(channel { it.red }, channel { it.green }, channel { it.blue })
}

/** 0 = 3000K amber … 100 = 6000K cool white. */
fun lampColor(colorValue: Float): Color = lampScale(colorValue, LAMP_YELLOW, BeamColors.extra.mixTile, LAMP_WHITE)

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

/** Light theme: a thin line around lamp light, which would blend into the surface. */
fun Modifier.lampEdge(shape: Shape): Modifier =
    if (H4.LampLine == Color.Transparent) this else border(1.dp, H4.LampLine, shape)

/** Power symbol drawn as vectors (the ⏻ glyph is missing from many phone fonts). */
@Composable
fun PowerIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stroke = size.minDimension * 0.12f
        val inset = stroke / 2 + size.minDimension * 0.08f
        drawArc(
            color = tint, startAngle = -60f, sweepAngle = 300f, useCenter = false,
            topLeft = Offset(inset, inset), size = Size(size.width - 2 * inset, size.height - 2 * inset),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawLine(
            tint, Offset(size.width / 2, size.height * 0.06f), Offset(size.width / 2, size.height * 0.48f),
            strokeWidth = stroke, cap = StrokeCap.Round,
        )
    }
}
