package com.h4control.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.h4control.effects.PreviewFrame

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
        for (r in 0 until rows) for (c in 0 until cols) {
            val center = Offset(c * (d + g) + d / 2, r * (d + g) + d / 2)
            val f = frames[r * cols + c]
            val level = ((f?.brightness ?: 0f) / 100f).coerceIn(0f, 1f)
            if (f != null && level > 0f) {
                val tint = lampColor(f.color)
                drawCircle(
                    Brush.radialGradient(listOf(tint.copy(alpha = 0.55f * level), Color.Transparent), center, d),
                    radius = d, center = center,
                )
                drawCircle(tint.copy(alpha = 0.35f + 0.65f * level), radius = d / 2, center = center)
            } else {
                drawCircle(H4.Surface2, radius = d / 2, center = center)
                drawCircle(H4.Border, radius = d / 2, center = center, style = Stroke(1.dp.toPx()))
            }
        }
    }
}
