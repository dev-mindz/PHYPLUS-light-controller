package com.h4control.ui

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
    ColorPreset(Protocol.COLOR_WHITE.toFloat(), "WHITE"),
    ColorPreset(Protocol.COLOR_MIX.toFloat(), "MIX"),
    ColorPreset(Protocol.COLOR_YELLOW.toFloat(), "YELLOW"),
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
        height = 84.dp,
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
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.horizontalGradient(listOf(lampColor(100f), lampColor(50f), lampColor(0f))))
                    .border(1.dp, H4.Border, RoundedCornerShape(16.dp)),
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
                    color = Color.Black, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        },
        presets = {
            val nearest = COLOR_PRESETS.minBy { abs(it.value - value) }
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                COLOR_PRESETS.forEach { p ->
                    val active = p == nearest
                    val exact = abs(p.value - value) < 1f
                    val tint = lampColor(p.value)
                    val isYellow = p.value <= 25f
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .card(
                                selected = active,
                                fill = if (isYellow) Color(0xFF221D0B) else H4.Surface,
                                borderColor = if (active) (if (isYellow) H4.Amber else H4.Text) else H4.Border,
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        HeadlightIcon(
                            tint = if (active && !exact) lampColor(value) else tint,
                            beamColor = if (p.value == 50f) H4.Amber else tint,
                            modifier = Modifier.width(36.dp).height(22.dp),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${kelvinOf(if (active) value else p.value)}K",
                            color = if (isYellow) H4.Amber else H4.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                        )
                        Text(
                            if (active && !exact) "CUSTOM" else p.label,
                            color = if (isYellow) H4.Amber.copy(alpha = 0.8f) else H4.Muted, fontSize = 12.sp,
                        )
                    }
                }
            }
        },
    )
}
