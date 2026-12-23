package com.h4control.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.h4control.ble.LinkState
import com.h4control.data.Slot
import com.h4control.data.SlotState
import com.h4control.effects.PreviewFrame
import kotlin.math.roundToInt

@Composable
fun LightGrid(
    rows: Int,
    cols: Int,
    slots: List<Slot>,
    stateOf: (Int) -> SlotState,
    /** Live effect / fade frame of a lamp, or null for its solid light. Like [stateOf] only read by that lamp's tile. */
    previewOf: (Int) -> PreviewFrame?,
    isOn: (Int) -> Boolean,
    linkOf: (String?) -> LinkState?,
    selected: Set<Int>,
    enabled: Boolean,
    onTap: (Int) -> Unit,
    onLongPress: (Slot) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val gap = Space.Gutter
        val tileW = (maxWidth - gap * (cols - 1)) / cols
        // Fill the free height, but never taller than 1.4x the tile width.
        val tileH = ((maxHeight - gap * (rows - 1)) / rows).coerceAtMost(tileW * 1.4f)
        Column(
            Modifier.fillMaxWidth().align(Alignment.Center),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            for (r in 0 until rows) {
                Row(Modifier.fillMaxWidth().height(tileH), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (c in 0 until cols) {
                        val slot = slots.getOrNull(r * cols + c) ?: continue
                        LightTile(
                            slot = slot,
                            powered = isOn(slot.index),
                            stateOf = stateOf,
                            previewOf = previewOf,
                            link = linkOf(slot.mac),
                            selected = slot.index in selected,
                            beamsRight = cols == 1 || c >= cols / 2.0,
                            enabled = enabled,
                            compact = rows * cols > 4,
                            narrow = tileW < NarrowTile,
                            short = tileH < ShortTile,
                            flat = tileH < FlatTile,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            onTap = { onTap(slot.index) },
                            onLongPress = { onLongPress(slot) },
                        )
                    }
                }
            }
        }
    }
}

/** What a tile shows of its lamp. */
private data class TileLook(val color: Float, val brightness: Float)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LightTile(
    slot: Slot,
    powered: Boolean,
    stateOf: (Int) -> SlotState,
    previewOf: (Int) -> PreviewFrame?,
    link: LinkState?,
    selected: Boolean,
    beamsRight: Boolean,
    enabled: Boolean,
    compact: Boolean,
    /** 3+ columns on a phone: less padding, no edit button (hold the tile), name shrinks to fit. */
    narrow: Boolean,
    short: Boolean,
    /** Very low (landscape with 2+ rows): bulb and name in one row. */
    flat: Boolean,
    modifier: Modifier,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val assigned = slot.mac != null
    // Read here, not in the grid: a light change redraws only the tiles whose lamp changed.
    val look by remember(slot.index, powered, stateOf, previewOf) {
        derivedStateOf {
            previewOf(slot.index)?.let { TileLook(it.color, it.brightness) }
                ?: stateOf(slot.index).let { TileLook(it.color, if (powered) it.brightness else 0f) }
        }
    }
    val (color, brightness) = look
    val tint = lampColor(color)
    val level = (brightness / 100f).coerceIn(0f, 1f)
    // Only a connected lamp can give light. Without this, a fade or effect lit the bulb of a missing lamp.
    val on = level > 0f && link == LinkState.READY
    Box(
        modifier
            // Selected = tonal accent fill (no outline), the same "on" language as the button groups.
            // Flat M3 fill, no glow: the lamp icon shows the colour and brightness.
            .card(
                radius = Corner.XL,
                // Selected = tonal fill in the lamp's own light colour (not the accent).
                fill = if (selected) lerp(scheme.surfaceContainerHigh, tint, if (on) 0.18f + 0.17f * level else 0.12f)
                else scheme.surfaceContainerHigh,
            )
            .combinedClickable(enabled = enabled, onClick = onTap, onLongClick = onLongPress)
            .padding(if (narrow || short) Space.S else Space.M),
    ) {
        val dot = when {
            !assigned -> scheme.onSurfaceVariant
            link == LinkState.READY -> H4.Green
            link == LinkState.CONNECTING -> H4.Warn
            else -> scheme.error
        }
        // Fixed height: the dot must not jump when the % label appears / disappears.
        Row(Modifier.height(24.dp).padding(start = Space.XS), verticalAlignment = Alignment.CenterVertically) {
            Dot(dot, 8.dp)
            Gap(Space.S)
            Text(if (on) "${brightness.roundToInt()}%" else "", style = type.labelMedium, color = scheme.onSurfaceVariant, maxLines = 1)
        }
        if (!narrow) IconButton(
            onClick = onLongPress,
            enabled = enabled,
            modifier = Modifier.align(Alignment.TopEnd).offset(x = Space.S, y = (-Space.S)).size(40.dp),
        ) {
            Icon(Sym.Edit, "Rename", tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
        if (flat) {
            // Too low for bulb above name (landscape, 2+ rows): bulb and name side by side,
            // centred in the whole tile.
            Row(
                Modifier.fillMaxSize().padding(horizontal = Space.S),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    if (on) Sym.Lightbulb else Sym.LightOff, if (on) "Light on" else "Light off",
                    tint = if (on) tint else scheme.onSurfaceVariant.copy(alpha = if (assigned) 0.7f else 0.3f),
                    modifier = Modifier.size(20.dp),
                )
                Gap(Space.XS)
                BasicText(
                    slot.name,
                    style = type.titleSmall.copy(color = if (assigned) scheme.onSurface else scheme.onSurfaceVariant),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = type.titleSmall.fontSize),
                )
            }
            return@Box
        }
        // Below the 24 dp status row, centred in the room that is left. Short tiles (2+ rows on a
        // phone) get a smaller bulb and a name that shrinks, so the name is never cut off.
        Column(
            Modifier.fillMaxSize().padding(top = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // Material Symbols: lit bulb (fill 1, in the lamp's light colour) or light_off when dark or not connected.
            Icon(
                if (on) Sym.Lightbulb else Sym.LightOff, if (on) "Light on" else "Light off",
                tint = if (on) tint else scheme.onSurfaceVariant.copy(alpha = if (assigned) 0.7f else 0.3f),
                modifier = Modifier.size(
                    when {
                        short -> 22.dp
                        compact -> 28.dp
                        else -> 40.dp
                    },
                ),
            )
            VGap(if (short) Space.XS else Space.S)
            val nameStyle = (if (compact || short) type.titleSmall else type.titleMedium)
                .copy(color = if (assigned) scheme.onSurface else scheme.onSurfaceVariant, textAlign = TextAlign.Center)
            if (narrow || short) {
                // Shrinks (down to 10 sp) instead of being cut; two lines only where there is room.
                BasicText(
                    slot.name, style = nameStyle, maxLines = if (short) 1 else 2, overflow = TextOverflow.Ellipsis,
                    autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = nameStyle.fontSize),
                )
            } else {
                Text(slot.name, style = nameStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // The dimmed bulb already says "not assigned" where there is no room for the text.
            if (!assigned && !short) Text(
                if (narrow) "Not set" else "Not assigned", style = type.labelSmall, color = scheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Below this tile width (3+ columns on a phone) a lamp tile switches to its narrow layout. */
private val NarrowTile = 136.dp

/** Below this tile height (2+ rows on a phone) the bulb and name get smaller. */
private val ShortTile = 132.dp

/** Below this tile height there is no room for bulb above name: they sit side by side. */
private val FlatTile = 88.dp
