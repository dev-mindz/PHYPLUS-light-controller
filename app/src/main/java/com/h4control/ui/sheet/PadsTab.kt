@file:OptIn(ExperimentalMaterial3Api::class)

package com.h4control.ui.sheet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.h4control.effects.Effect
import com.h4control.data.Slot
import com.h4control.effects.PreviewFrame
import com.h4control.ui.BeamToggleGroup
import com.h4control.ui.Corner
import com.h4control.ui.H4
import com.h4control.ui.MainViewModel
import com.h4control.ui.Space
import com.h4control.ui.SupportingText
import com.h4control.ui.Sym
import com.h4control.ui.VGap
import com.h4control.ui.card
import com.h4control.ui.lampColor
import kotlin.math.floor

/** Strobe / Multicolor / Invert for the pads (left pane in landscape, above the pads in portrait). */
@Composable
internal fun PadsToggles(vm: MainViewModel, landscape: Boolean = false) {
    val padsInvert by vm.padsInvert.collectAsStateWithLifecycle()
    val padsStrobe by vm.c.engine.padsStrobe.collectAsStateWithLifecycle()
    val padsMulti by vm.c.engine.padsMulticolor.collectAsStateWithLifecycle()
    BeamToggleGroup(listOf(
        iconToggle("Strobe", padsStrobe, Sym.Bolt) { vm.setPadsStrobe(it) },
        multicolorToggle(padsMulti) { vm.c.engine.padsMulticolor.value = it; vm.c.engine.refreshPads() },
        iconToggle("Invert", padsInvert, Sym.InvertColors) { vm.setPadsInvert(it) },
    ), height = ControlHeight)
    SupportingText(
        when {
            padsStrobe -> "Hold a pad = that light strobes (speed below)." +
                if (padsInvert) " Lights off otherwise." else " Lights on otherwise."
            padsInvert -> "Lights off. Hold a pad = that light ON."
            else -> "Lights on. Hold a pad = that light OFF."
        } + " Multi-touch works; colors from the main screen.",
        Modifier.padding(top = Space.S),
    )
    if (landscape) {
        // Landscape: the speed slider sits here, between the toggles and Stop, so the pads get
        // the whole right pane.
        val padsStrobe by vm.c.engine.padsStrobe.collectAsStateWithLifecycle()
        SpeedSlider(vm, if (padsStrobe) "Strobe speed" else "Strobe speed (strobe off)", top = Space.M, strobe = true, ends = false)
    }
    VGap(if (landscape) Space.L else Space.S)
}

@Composable
internal fun ColumnScope.PadsTab(
    vm: MainViewModel,
    rows: Int,
    cols: Int,
    slots: List<Slot>,
    preview: Map<Int, PreviewFrame>,
    landscape: Boolean = false,
) {
    // Opening the tab changes nothing: the first pad press takes the lamps over (see
    // LightController.pad). Leaving the tab gives them back.
    DisposableEffect(Unit) {
        onDispose { vm.exitPads() }
    }
    val padsStrobe by vm.c.engine.padsStrobe.collectAsStateWithLifecycle()
    PadGrid(rows, cols, slots, preview, Modifier.weight(1f)) { i, on -> vm.pad(i, on) }
    if (landscape) {
        VGap(Space.M)
        return
    }
    SpeedSlider(vm, if (padsStrobe) "Strobe speed" else "Strobe speed (strobe off)", top = Space.M, strobe = true)
}

/** MPC-style pads laid out like the physical grid. Every finger is tracked on its own. */
@Composable
private fun PadGrid(
    rows: Int,
    cols: Int,
    slots: List<Slot>,
    frames: Map<Int, PreviewFrame>,
    modifier: Modifier = Modifier,
    onPad: (Int, Boolean) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val currentOnPad by rememberUpdatedState(onPad)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val gap = Space.Gutter
        val padW = (maxWidth - gap * (cols - 1)) / cols
        // Pads share all the height they get (big targets to hit without looking).
        val padH = if (maxHeight != Dp.Infinity) (maxHeight - gap * (rows - 1)) / rows else min(padW, 150.dp)
        val totalH = padH * rows + gap * (rows - 1)
        Box(
            Modifier
                .fillMaxWidth()
                .height(totalH)
                .pointerInput(rows, cols) {
                    val gapPx = gap.toPx()
                    val pw = padW.toPx()
                    val ph = padH.toPx()
                    fun padAt(o: Offset): Int? {
                        val c = floor(o.x / (pw + gapPx)).toInt()
                        val r = floor(o.y / (ph + gapPx)).toInt()
                        if (c !in 0 until cols || r !in 0 until rows) return null
                        if (o.x - c * (pw + gapPx) > pw || o.y - r * (ph + gapPx) > ph) return null // in a gap
                        return r * cols + c
                    }
                    awaitPointerEventScope {
                        var held = emptySet<Int>()
                        while (true) {
                            val ev = awaitPointerEvent()
                            val now = ev.changes.filter { it.pressed }.mapNotNull { padAt(it.position) }.toSet()
                            ev.changes.forEach { it.consume() }
                            (now - held).forEach {
                                currentOnPad(it, true)
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            (held - now).forEach { currentOnPad(it, false) }
                            held = now
                        }
                    }
                },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                for (r in 0 until rows) {
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        for (c in 0 until cols) {
                            val i = r * cols + c
                            val f = frames[i]
                            val lit = (f?.brightness ?: 0f) > 0f
                            val tint = lampColor(f?.color ?: 100f)
                            Box(
                                Modifier
                                    .width(padW)
                                    .height(padH)
                                    .card(
                                        radius = Corner.XL,
                                        // Lit = a flat tonal fill in the lamp colour (M3: no glow, no outline).
                                        fill = if (lit) lerp(MaterialTheme.colorScheme.surfaceContainerHigh, tint, 0.45f)
                                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    )
                                    .padding(Space.L),
                            ) {
                                Text("${i + 1}", style = MaterialTheme.typography.labelLarge, color = if (lit) H4.Text else H4.Muted)
                                Text(
                                    slots.getOrNull(i)?.name ?: "",
                                    color = if (lit) H4.Text else H4.Muted,
                                    style = if (rows > 2) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.align(Alignment.BottomStart),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The Pads tab: pad toggles, then the pads filling the rest of the sheet. */
internal object PadsSheetTab : SheetTab {
    override val label = "Pads"
    override fun owns(running: Effect, padMode: Boolean) = padMode
    override val scrolls = false
    override val stopResetsPads = true

    @Composable
    override fun Preview(s: SheetContext) =
        EffectPreviewCard(s.vm, s.cfg.rows, s.cfg.cols, s.preview, s.running, s.hasLights, padsTab = true)

    @Composable
    override fun ColumnScope.Settings(s: SheetContext, landscape: Boolean) = PadsToggles(s.vm, landscape)

    @Composable
    override fun ColumnScope.Body(s: SheetContext, landscape: Boolean) =
        PadsTab(s.vm, s.cfg.rows, s.cfg.cols, s.cfg.slots, s.preview, landscape)
}
