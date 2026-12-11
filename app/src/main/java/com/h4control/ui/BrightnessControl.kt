package com.h4control.ui

import androidx.compose.material3.MaterialTheme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import kotlin.math.abs
import kotlin.math.roundToInt

/** Left to right: brightest first. The hold-slider runs the same way (left = 100 %). */
val BRIGHTNESS_PRESETS = listOf(100, 75, 50, 25)

/**
 * Four preset buttons. Tap = apply preset. Hold ≥ 200 ms = the buttons morph into one
 * 1–100 % track that follows the finger; release snaps back to the presets.
 *
 * @param onChange (value, final): final=false while dragging, true on tap/release.
 */
@Composable
fun BrightnessControl(
    value: Float,
    tint: Color,
    enabled: Boolean,
    onChange: (Float, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    fun pct(f: Float) = (100f - f * 100f).coerceIn(1f, 100f).roundToInt().toFloat()
    val nearest = BRIGHTNESS_PRESETS.minBy { abs(it - value) }

    HoldSlider(
        enabled = enabled,
        height = 56.dp,
        modifier = modifier,
        onTap = { f ->
            val idx = (f * BRIGHTNESS_PRESETS.size).toInt().coerceIn(0, BRIGHTNESS_PRESETS.lastIndex)
            onChange(BRIGHTNESS_PRESETS[idx].toFloat(), true)
        },
        onSlide = { f, final -> onChange(pct(f), final) },
        track = { f ->
            val v = pct(f)
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .fillMaxWidth(v / 100f)
                        .clip(RoundedCornerShape(50))
                        .background(Brush.horizontalGradient(listOf(tint, tint.copy(alpha = 0.25f)))),
                )
                Text(
                    "${v.roundToInt()}%",
                    color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        },
        presets = {
            val scheme = MaterialTheme.colorScheme
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(Space.Gutter)) {
                BRIGHTNESS_PRESETS.forEach { p ->
                    val active = p == nearest
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(50))
                            .background(if (active) scheme.inverseSurface else scheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (active && value.roundToInt() != p) "${value.roundToInt()}%" else "$p%",
                            color = if (active) scheme.inverseOnSurface else scheme.onSurface,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        },
    )
}
