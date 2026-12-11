package com.h4control.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.padding

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.h4control.ble.Protocol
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
        height = 80.dp,
        modifier = modifier,
        onTap = { f ->
            val idx = (f * COLOR_PRESETS.size).toInt().coerceIn(0, COLOR_PRESETS.lastIndex)
            onChange(COLOR_PRESETS[idx].value, true)
        },
        onSlide = { f, final -> onChange(colorAt(f), final) },
        track = { f ->
            val v = colorAt(f)
            BoxWithConstraints(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Brush.horizontalGradient(listOf(lampColor(100f), lampColor(50f), lampColor(0f)))),
            ) {
                val x = maxWidth * f
                Box(
                    Modifier
                        .offset(x = (x - 3.dp).coerceIn(0.dp, maxWidth - 6.dp))
                        .width(6.dp)
                        .fillMaxHeight()
                        .background(Color.Black.copy(alpha = 0.75f)),
                )
                Text(
                    "${kelvinOf(v)}K",
                    color = Color.Black, style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        },
        presets = {
            val nearest = COLOR_PRESETS.minBy { abs(it.value - value) }
            val scheme = MaterialTheme.colorScheme
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(Space.Gutter)) {
                COLOR_PRESETS.forEach { p ->
                    val active = p == nearest
                    val exact = abs(p.value - value) < 1f
                    val tint = lampColor(p.value)
                    val isYellow = p.value <= 25f
                    val accent = if (isYellow) H4.Lamp else scheme.onSurface
                    Row(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .card(
                                selected = active,
                                radius = 20.dp,
                                fill = if (active && isYellow) H4.LampDim else scheme.surfaceContainerHigh,
                                borderColor = if (active) accent else Color.Transparent,
                            )
                            .padding(horizontal = Space.M),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HeadlightIcon(
                            tint = if (active && !exact) lampColor(value) else tint,
                            beamColor = if (p.value == 50f) H4.Lamp else tint,
                            modifier = Modifier.width(28.dp).height(18.dp),
                        )
                        Gap(Space.S)
                        Column {
                            Text(
                                "${kelvinOf(if (active) value else p.value)}K",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (active) accent else scheme.onSurface,
                                maxLines = 1,
                            )
                            Text(
                                if (active && !exact) "Custom" else p.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active && isYellow) H4.Lamp.copy(alpha = 0.8f) else scheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        },
    )
}
