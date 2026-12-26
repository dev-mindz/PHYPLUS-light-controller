package com.h4control.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.h4control.effects.PreviewFrame
import kotlin.math.sqrt

/**
 * A dot per light in the physical grid layout, lit with the live effect frame.
 * Used at the top of the effects sheet so the effect stays visible while the sheet covers the grid.
 */
@Composable
fun MiniGrid(rows: Int, cols: Int, frames: Map<Int, PreviewFrame>, dot: Dp = 22.dp, gap: Dp = 14.dp) {
    val w = dot * cols + gap * (cols - 1)
    val h = dot * rows + gap * (rows - 1)
    Canvas(Modifier.size(w, h)) {
        val d = dot.toPx()
        val g = gap.toPx()
        // Light theme: a dark panel behind the dots, so yellow, white and off stay easy to tell apart.
        if (H4.LampPanel != Color.Transparent) {
            val pad = PanelPad.toPx()
            drawRoundRect(
                H4.LampPanel, Offset(-pad, -pad), Size(size.width + 2 * pad, size.height + 2 * pad),
                CornerRadius(d / 2 + pad),
            )
        }
        for (r in 0 until rows) for (c in 0 until cols) {
            val center = Offset(c * (d + g) + d / 2, r * (d + g) + d / 2)
            val f = frames[r * cols + c]
            val level = ((f?.brightness ?: 0f) / 100f).coerceIn(0f, 1f)
            // Continuous: the dark dot is always drawn and the lamp colour fades in on top, so a
            // dim frame never jumps between "off" and "on" looks (that read as flicker).
            drawCircle(H4.LampOff, radius = d / 2, center = center)
            if (f != null && level > 0f) {
                drawCircle(lampColor(f.color).copy(alpha = sqrt(level)), radius = d / 2, center = center)
            } else {
                drawCircle(H4.LampOffEdge, radius = d / 2, center = center, style = Stroke(1.dp.toPx()))
            }
        }
    }
}

/** How far the panel sticks out around the dots; fits in the lowest preview card. */
private val PanelPad = 6.dp
