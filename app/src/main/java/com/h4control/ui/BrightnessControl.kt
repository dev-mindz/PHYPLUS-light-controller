package com.h4control.ui

import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt

/** Relative luminance at which black and white text have the same contrast (WCAG). */
private const val EQUAL_CONTRAST = 0.179f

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
                    .clip(CircleShape)
                    .background(H4.lampTrack(MaterialTheme.colorScheme.surfaceContainerHigh)),
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .fillMaxWidth(v / 100f)
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(tint, H4.lampFaint(tint)))),
                )
                // Normal text on the track, black on the lit part once that is light enough. The edge of
                // the lit part can run through the number: each side then gets its own colour.
                val scheme = MaterialTheme.colorScheme
                val edge = 1f - v / 100f
                val atText = ((0.5f - edge) / (v / 100f)).coerceIn(0f, 1f)
                val behind = lerp(H4.lampTrack(scheme.surfaceContainerHigh), tint, 1f - 0.75f * atText)
                val onLit = if (behind.luminance() > EQUAL_CONTRAST) H4.OnLamp else scheme.onSurface
                val text = rememberTextMeasurer().measure("${v.roundToInt()}%", HoldSliderValueStyle, maxLines = 1)
                Spacer(
                    Modifier.fillMaxSize()
                        .semantics { this.text = AnnotatedString("${v.roundToInt()}%") }
                        .drawBehind {
                            val at = Offset((size.width - text.size.width) / 2, (size.height - text.size.height) / 2)
                            val x = size.width * edge
                            clipRect(right = x) { drawText(text, scheme.onSurface, at) }
                            clipRect(left = x) { drawText(text, onLit, at) }
                        },
                )
            }
        },
        presets = {
            // Material 3 connected button group (single choice); the parent HoldSlider handles touch.
            ConnectedGroupFace(
                BRIGHTNESS_PRESETS.size, BRIGHTNESS_PRESETS.indexOf(nearest), height = 56.dp,
                label = { "Brightness ${BRIGHTNESS_PRESETS[it]}%" },
                onSelect = { if (enabled) onChange(BRIGHTNESS_PRESETS[it].toFloat(), true) },
            ) { i, active ->
                val p = BRIGHTNESS_PRESETS[i]
                Text(
                    if (active && value.roundToInt() != p) "${value.roundToInt()}%" else "$p%",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        },
    )
}
