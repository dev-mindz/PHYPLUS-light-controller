package com.h4control.ui

import androidx.compose.material3.MaterialTheme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.h4control.data.Preset
import com.h4control.data.SlotState
import kotlin.math.roundToInt

/**
 * Four user presets: tap = apply, hold = "save the current state here?" (OK / CANCEL).
 * A preset holds the whole state: lights, colour, brightness and the running effect / music mode.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PresetRow(
    presets: List<Preset?>,
    current: Map<Int, SlotState>,
    enabled: Boolean,
    /** Name of the effect a preset runs, or null for solid light. */
    effectLabel: (Preset) -> String?,
    /** The app shows exactly this preset now. */
    isActive: (Preset) -> Boolean,
    onApply: (Int) -> Unit,
    onSave: (Int) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    var confirm by remember { mutableStateOf<Int?>(null) }

    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.Gutter)) {
        presets.forEachIndexed { n, p ->
            val states = p?.states?.filterKeys { it in current.keys }.orEmpty()
            val first = states.values.firstOrNull()
            val mixed = states.values.distinct().size > 1
            val active = p != null && isActive(p)
            val fx = p?.let(effectLabel)
            // M3 standard button group of toggle buttons: round at rest, squeezes while pressed,
            // the preset that matches the lights now turns square-ish with the accent fill.
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val corner by animateDpAsState(
                when { pressed -> 12.dp; active -> 16.dp; else -> 28.dp },
                spring(stiffness = Spring.StiffnessMediumLow), label = "corner",
            )
            val bg by animateColorAsState(if (active) scheme.primary else scheme.surfaceContainerHigh, label = "bg")
            val fg by animateColorAsState(if (active) scheme.onPrimary else scheme.onSurface, label = "fg")
            Column(
                Modifier
                    .weight(1f)
                    .height(72.dp)
                    .clip(RoundedCornerShape(corner))
                    .background(bg)
                    .combinedClickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        enabled = enabled,
                        onClick = { onApply(n) },
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            confirm = n
                        },
                    )
                    .alpha(if (enabled) 1f else 0.4f)
                    .padding(horizontal = Space.S, vertical = Space.S),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (first != null) {
                        val c1 = lampColor(first.color)
                        val c2 = lampColor(states.values.last().color)
                        Box(
                            Modifier.size(10.dp).clip(CircleShape).background(
                                Brush.horizontalGradient(0.5f to c1, 0.5f to c2),
                            ).alpha(0.4f + 0.6f * first.brightness / 100f),
                        )
                        Gap(Space.XS + 2.dp)
                    }
                    Text("P${n + 1}", style = type.titleSmall, color = fg)
                }
                // Line 1: the light. Line 2: the effect it runs (blank for solid light).
                Text(
                    when {
                        first == null -> "Empty"
                        p?.power == false -> "Lights off"
                        mixed -> "Mixed"
                        else -> "${kelvinOf(first.color)}K ${first.brightness.roundToInt()}%"
                    },
                    style = type.labelSmall, color = fg.copy(alpha = 0.75f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (fx != null && p?.power != false) {
                    Text(
                        displayName(fx), style = type.labelSmall, color = if (active) fg else scheme.primary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    confirm?.let { n ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Save preset P${n + 1}?") },
            text = {
                Text(
                    "Saves everything as it is now: lights on/off, colour and brightness of every light, " +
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
