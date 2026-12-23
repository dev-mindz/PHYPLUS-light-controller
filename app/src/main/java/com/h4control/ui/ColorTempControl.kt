package com.h4control.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.h4control.ble.Protocol
import com.h4control.ble.kelvinOf
import kotlin.math.abs
import kotlin.math.roundToInt

private data class ColorPreset(val value: Float, val label: String)

/** Left to right: white → mix → yellow. The hold-slider runs the same way. */
private val COLOR_PRESETS = listOf(
    ColorPreset(Protocol.COLOR_WHITE.toFloat(), "White"),
    ColorPreset(Protocol.COLOR_MIX.toFloat(), "Mix"),
    ColorPreset(Protocol.COLOR_YELLOW.toFloat(), "Yellow"),
)

/**
 * Three colour-temperature buttons. Tap = preset. Hold ≥ 200 ms = one white→yellow gradient
 * track that follows the finger (any mix in between); release snaps back to the buttons.
 */
@Composable
fun ColorTempControl(
    value: Float,
    enabled: Boolean,
    onChange: (Float, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    fun colorAt(f: Float) = (100f - f * 100f).coerceIn(0f, 100f).roundToInt().toFloat()

    HoldSlider(
        enabled = enabled,
        height = 56.dp,
        modifier = modifier,
        onTap = { f ->
            val idx = (f * COLOR_PRESETS.size).toInt().coerceIn(0, COLOR_PRESETS.lastIndex)
            onChange(COLOR_PRESETS[idx].value, true)
        },
        onSlide = { f, final -> onChange(colorAt(f), final) },
        track = { f ->
            val v = colorAt(f)
            val label = "${kelvinOf(v)}K"
            val text = rememberTextMeasurer().measure(label, MaterialTheme.typography.titleLarge, maxLines = 1)
            Spacer(
                Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(lampColor(100f), lampColor(50f), lampColor(0f))))
                    .semantics { this.text = AnnotatedString(label) }
                    .drawBehind {
                        val at = Offset((size.width - text.size.width) / 2, (size.height - text.size.height) / 2)
                        val bar = 6.dp.toPx()
                        // The bar gets its own layer and the outline of the text is cut out of it, so the
                        // track's gradient shows through as an outline around the number.
                        drawContext.canvas.saveLayer(size.toRect(), Paint())
                        drawRect(
                            Color.Black.copy(alpha = 0.75f),
                            Offset((size.width * f - bar / 2).coerceIn(0f, size.width - bar), 0f), Size(bar, size.height),
                        )
                        drawText(
                            text, Color.Black, at,
                            drawStyle = Stroke(12.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                            blendMode = BlendMode.Clear,
                        )
                        drawContext.canvas.restore()
                        drawText(text, Color.Black, at, drawStyle = Fill)
                    },
            )
        },
        presets = {
            // Material 3 connected button group (single choice); the parent HoldSlider handles touch.
            val nearest = COLOR_PRESETS.minBy { abs(it.value - value) }
            ConnectedGroupFace(
                COLOR_PRESETS.size, COLOR_PRESETS.indexOf(nearest), height = 56.dp,
                label = { "${kelvinOf(COLOR_PRESETS[it].value)}K ${COLOR_PRESETS[it].label}" },
                onSelect = { if (enabled) onChange(COLOR_PRESETS[it].value, true) },
            ) { i, active ->
                val p = COLOR_PRESETS[i]
                val exact = abs(p.value - value) < 1f
                val tint = lampColor(p.value)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // On the accent fill the lamp colour can vanish (yellow on amber): use the content colour.
                    val onFill = LocalContentColor.current
                    // Material Symbols, owner's pick: sunny = 6000K white, cloud = 4300K, weather mix = 3000K.
                    Icon(
                        when (i) { 0 -> Sym.WbSunny; 1 -> Sym.Cloud; else -> Sym.WeatherMix },
                        null,
                        tint = if (active) onFill else tint,
                        modifier = Modifier.size(24.dp),
                    )
                    Gap(Space.S)
                    Column {
                        Text(
                            "${kelvinOf(if (active) value else p.value)}K",
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                        )
                        if (showHints()) {
                            Text(
                                if (active && !exact) "Custom" else p.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = LocalContentColor.current.copy(alpha = 0.75f),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        },
    )
}
