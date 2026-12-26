package com.h4control.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.h4control.ble.kelvinOf
import com.h4control.data.Preset
import com.h4control.effects.PreviewFrame
import kotlin.math.roundToInt

/** What [PresetRow] must not forget when the phone turns: the preset tapped last and the open "Save preset" dialog. */
class PresetRowMemory(val tapped: MutableState<Int?>, val confirm: MutableState<Int?>)

@Composable
fun rememberPresetRowMemory(): PresetRowMemory {
    val tapped = rememberSaveable { mutableStateOf<Int?>(null) }
    val confirm = rememberSaveable { mutableStateOf<Int?>(null) }
    return remember(tapped, confirm) { PresetRowMemory(tapped, confirm) }
}

/**
 * Four user presets: tap = apply, hold = "save the current state here?" (OK / CANCEL).
 * A preset holds the whole state: lights, colour, brightness and the running effect / music mode.
 *
 * Each button shows its number as dice pips, no text. The preset the user tapped takes the colour
 * of its light while the lights still show it, and follows the live effect (a strobe preset
 * blinks along). Untapped presets stay neutral.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PresetRow(
    presets: List<Preset?>,
    lampCount: Int,
    enabled: Boolean,
    /** Name of the effect a preset runs, or null for solid light (TalkBack only). */
    effectLabel: (Preset) -> String?,
    /** The app shows exactly this preset now. Reads snapshot state: the row redraws only when the answer changes. */
    isActive: (Preset) -> Boolean,
    /** Live effect frame of the first lamp, or null when no effect runs. Only read while an effect preset is lit. */
    liveFrame: () -> PreviewFrame? = { null },
    /** State of the row. The caller keeps it: portrait and landscape are different layouts, so what the row remembers itself is gone after a turn. */
    memory: PresetRowMemory,
    onApply: (Int) -> Unit,
    onSave: (Int) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    var confirm by memory.confirm
    var tapped by memory.tapped

    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        presets.forEachIndexed { n, p ->
            val states = p?.states?.filterKeys { it < lampCount }.orEmpty()
            // The light the preset stands for: that of its first lamp that is on.
            val first = states.filterKeys { it !in p?.offLamps.orEmpty() }.values.firstOrNull() ?: states.values.firstOrNull()
            val active by remember(p, isActive) { derivedStateOf { p != null && isActive(p) } }
            val shown = p != null && tapped == n && active
            val frame = if (shown && p.effect != null) liveFrame() else null
            val neutral = scheme.surfaceContainerHighest
            // Solid preset: its own light. Effect preset: the live frame, so it blinks with the lamps.
            val lit: Color? = when {
                !shown -> null
                p.power == false -> null
                frame != null ->
                    lerp(H4.lampBase(neutral), lampColor(frame.color), (frame.brightness / 100f).coerceIn(0f, 1f))
                first != null -> lerp(H4.lampBase(neutral), lampColor(first.color), (0.35f + 0.65f * first.brightness / 100f).coerceIn(0f, 1f))
                else -> null
            }
            val calm by animateColorAsState(lit ?: neutral, label = "bg")
            // No fade while an effect drives the colour: a strobe must stay crisp.
            val bg = if (lit != null && frame != null) lit else calm
            val pip = when {
                p == null -> scheme.onSurfaceVariant.copy(alpha = 0.75f)
                lit != null -> contentColorOn(bg)
                else -> scheme.onSurface
            }
            val interaction = remember { MutableInteractionSource() }
            val shape = connectedItemShape(n, presets.size, shown, 56.dp)
            val fx = p?.let(effectLabel)
            Box(
                Modifier
                    .weight(1f)
                    .height(56.dp) // same height as colour temperature and brightness
                    .alpha(if (enabled) 1f else 0.4f) // locked: the whole button fades, as in HoldSlider
                    .absorbTaps(!enabled)
                    .clip(shape)
                    .background(bg)
                    .then(if (lit != null) Modifier.lampEdge(shape) else Modifier)
                    .combinedClickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        enabled = enabled,
                        onClick = {
                            if (p != null) tapped = n
                            onApply(n)
                        },
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            confirm = n
                        },
                    )
                    .semantics {
                        contentDescription = "Preset ${n + 1}: " + when {
                            p == null -> "empty"
                            p.power == false -> "lights off"
                            fx != null -> displayName(fx)
                            first != null -> "${kelvinOf(first.color)}K ${first.brightness.roundToInt()}%"
                            else -> "saved"
                        }
                        selected = shown
                    },
                contentAlignment = Alignment.Center,
            ) {
                DicePips(n + 1, pip, hollow = p == null, modifier = Modifier.size(20.dp))
            }
        }
    }

    confirm?.let { n ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Save preset P${n + 1}?") },
            text = {
                Text(
                    "Saves everything as it is now: on/off, color and brightness of every light, " +
                        "the running effect or music mode and its settings" +
                        (if (presets.getOrNull(n) != null) ". Replaces what P${n + 1} holds now." else "."),
                )
            },
            confirmButton = {
                TextButton(onClick = { onSave(n); confirm = null }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
        )
    }
}

/** Dice face for 1 to 6: filled pips, or rings for an empty preset. */
@Composable
private fun DicePips(count: Int, color: Color, hollow: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val r = size.minDimension * 0.13f
        val lo = size.minDimension * 0.22f
        val hi = size.minDimension * 0.78f
        val mid = size.minDimension * 0.5f
        val spots = when (count) {
            1 -> listOf(mid to mid)
            2 -> listOf(lo to hi, hi to lo)
            3 -> listOf(lo to hi, mid to mid, hi to lo)
            4 -> listOf(lo to lo, hi to lo, lo to hi, hi to hi)
            5 -> listOf(lo to lo, hi to lo, mid to mid, lo to hi, hi to hi)
            else -> listOf(lo to lo, hi to lo, lo to mid, hi to mid, lo to hi, hi to hi)
        }
        for ((x, y) in spots) {
            if (hollow) drawCircle(color, r, Offset(x, y), style = Stroke(r * 0.45f))
            else drawCircle(color, r, Offset(x, y))
        }
    }
}
