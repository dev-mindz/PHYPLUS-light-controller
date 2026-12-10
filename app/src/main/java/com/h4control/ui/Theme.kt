package com.h4control.ui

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object H4 {
    val Bg = Color(0xFF0A0A0C)
    val Surface = Color(0xFF141418)
    val Surface2 = Color(0xFF1C1C22)
    val Border = Color(0xFF2A2A33)
    val Text = Color(0xFFF8FAFC)
    val Muted = Color(0xFF8B93A1)
    val Amber = Color(0xFFFACC15)
    val Green = Color(0xFF22C55E)
    val Red = Color(0xFFEF4444)
    val CoolWhite = Color(0xFFEAF2FF)

    val Label = TextStyle(color = Muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp)
}

/** 0 = 3000K amber … 100 = 6000K cool white. */
fun lampColor(colorValue: Float): Color = lerp(H4.Amber, H4.CoolWhite, (colorValue / 100f).coerceIn(0f, 1f))

/** Colour value → nominal kelvin: 0 = 3000K, 50 = 4300K, 100 = 6000K, linear in between. Rounded to 100K. */
fun kelvinOf(colorValue: Float): Int {
    val v = colorValue.coerceIn(0f, 100f)
    val k = if (v <= 50f) 3000f + v / 50f * 1300f else 4300f + (v - 50f) / 50f * 1700f
    return (k / 100f).roundToInt() * 100
}

fun colorLabel(colorValue: Float): String = when (colorValue.roundToInt()) {
    100 -> "6000K COOL WHITE"
    50 -> "4300K MIX"
    0 -> "3000K YELLOW"
    else -> "${kelvinOf(colorValue)}K"
}

@Composable
fun H4Theme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = H4.Amber,
            onPrimary = Color.Black,
            background = H4.Bg,
            surface = H4.Surface,
            onSurface = H4.Text,
            onBackground = H4.Text,
            surfaceVariant = H4.Surface2,
            outline = H4.Border,
            error = H4.Red,
        ),
        content = content,
    )
}

@Composable
fun Dot(color: Color, size: Dp = 9.dp) =
    Box(Modifier.size(size).clip(CircleShape).background(color))

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) =
    Text(text, style = H4.Label, modifier = modifier)

/** Rounded outlined surface used everywhere in the designs. */
fun Modifier.card(
    selected: Boolean = false,
    radius: Dp = 16.dp,
    fill: Color = H4.Surface,
    borderColor: Color = if (selected) H4.Text else H4.Border,
): Modifier = this
    .clip(RoundedCornerShape(radius))
    .background(fill)
    .border(BorderStroke(if (selected) 2.dp else 1.dp, borderColor), RoundedCornerShape(radius))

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

@Composable
fun Gap(w: Dp) = Spacer(Modifier.width(w))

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
