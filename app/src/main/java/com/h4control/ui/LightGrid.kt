package com.h4control.ui

import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.h4control.ble.LinkState
import com.h4control.data.MAX_DIM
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
    /** Live frame of the effect or pads on a lamp, or null when none runs. Like [stateOf] only read by that lamp's tile. */
    previewOf: (Int) -> PreviewFrame?,
    /** Frame of a lamp that glides to another solid light, or null. */
    fadeOf: (Int) -> PreviewFrame? = { null },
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
                            fadeOf = fadeOf,
                            link = linkOf(slot.mac),
                            selected = slot.index in selected,
                            beamsRight = cols == 1 || c >= cols / 2.0,
                            enabled = enabled,
                            compact = rows * cols > 4,
                            narrow = tileW < NarrowTile,
                            short = tileH < ShortTile,
                            flat = tileH < FlatTile,
                            low = tileH < LowTile,
                            percent = !(rows == MAX_DIM && cols == MAX_DIM) && (tileH >= PercentTile || tileW >= NarrowTile),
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
private data class TileLook(val color: Float, val brightness: Float, val playing: Boolean = false)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LightTile(
    slot: Slot,
    powered: Boolean,
    stateOf: (Int) -> SlotState,
    previewOf: (Int) -> PreviewFrame?,
    fadeOf: (Int) -> PreviewFrame?,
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
    /** Lowest tile (4 rows in landscape): only the dot and the name. */
    low: Boolean,
    /** Room for the brightness next to the dot (never in 4x4). */
    percent: Boolean,
    modifier: Modifier,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val assigned = slot.mac != null
    // Read here, not in the grid: a light change redraws only the tiles whose lamp changed.
    val look by remember(slot.index, powered, stateOf, previewOf, fadeOf) {
        derivedStateOf {
            previewOf(slot.index)?.let { TileLook(it.color, it.brightness, playing = true) }
                ?: fadeOf(slot.index)?.let { TileLook(it.color, it.brightness) }
                ?: stateOf(slot.index).let { TileLook(it.color, if (powered) it.brightness else 0f) }
        }
    }
    val (color, brightness, playing) = look
    val tint = lampColor(color)
    val level = (brightness / 100f).coerceIn(0f, 1f)
    // An effect or pad plays on every tile, whatever is connected, so it can always be tried and seen.
    // Solid light (and a glide to it) only lights the bulb of a connected lamp.
    val on = level > 0f && (playing || link == LinkState.READY)
    val textColor = if (assigned) scheme.onSurface else scheme.onSurfaceVariant
    val pad = if (narrow || short) Space.S else Space.M
    // Narrow and very low (4x4 in portrait): a small bulb above a small name, dot in the corner.
    val tiny = flat && narrow && !percent
    Box(
        modifier
            // Selected = tonal accent fill (no outline), the same "on" language as the button groups.
            // Flat M3 fill, no glow: the lamp icon shows the colour and brightness.
            .card(
                radius = Corner.XL,
                // Selected = tonal fill in the lamp's own light colour (not the accent).
                fill = if (selected) H4.selectedLamp(color, if (on) level else null)
                else scheme.surfaceContainerHigh,
            )
            .absorbTaps(!enabled)
            .combinedClickable(enabled = enabled, onClick = onTap, onLongClick = onLongPress)
            .padding(horizontal = pad, vertical = if (low) 0.dp else if (tiny) Space.XS else pad),
    ) {
        val dot = when {
            !assigned -> scheme.onSurfaceVariant
            link == LinkState.READY -> H4.Green
            link == LinkState.CONNECTING -> H4.Warn
            else -> scheme.error
        }
        if (low) {
            Row(Modifier.fillMaxSize().padding(horizontal = Space.XS), verticalAlignment = Alignment.CenterVertically) {
                Dot(dot, 8.dp)
                Gap(Space.S)
                if (enabled) TileName(slot.name, type.titleSmall.copy(color = textColor))
            }
            return@Box
        }
        // Fixed height: the dot must not jump when the % label appears / disappears.
        // Next to a pencil the dot sits as far from the edges as the pencil does.
        val inset = if (narrow) Space.XS else Space.L - pad
        Row(Modifier.offset(y = if (narrow || flat) 0.dp else Space.M - pad).height(24.dp).padding(start = inset), verticalAlignment = Alignment.CenterVertically) {
            Dot(dot, 8.dp)
            Gap(Space.S)
            // Same colour as the name: grey is unreadable on the tile of a selected, bright lamp.
            if (on && percent) Text("${brightness.roundToInt()}%", style = type.labelMedium, color = textColor, maxLines = 1)
        }
        // Locked (not enabled): no pencil and no name, so it is clear at a glance that the tiles do nothing.
        if (!narrow && enabled) {
            // The icon sits PencilEdge from the top and the right of the tile, whatever the tile's padding.
            val out = pad - (PencilEdge - (PencilTouch - PencilIcon) / 2)
            IconButton(
                onClick = onLongPress,
                modifier = Modifier.align(Alignment.TopEnd).offset(x = out, y = -out).size(PencilTouch),
            ) {
                Icon(Sym.Edit, "Rename", tint = scheme.onSurfaceVariant, modifier = Modifier.size(PencilIcon))
            }
        }
        if (flat && !tiny) {
            // Too low for bulb above name (landscape, 2+ rows): bulb and name side by side,
            // centred in the whole tile.
            Row(
                // On a wide tile centred between the percentage and the pencil, clear of both.
                Modifier.fillMaxSize().padding(
                    start = if (narrow) Space.S else if (enabled) PercentRoom else Space.XXL,
                    end = if (narrow) Space.S else Space.XXL,
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                LampBulb(on, tint, assigned, 20.dp)
                if (enabled) {
                    Gap(Space.XS)
                    TileName(slot.name, type.titleSmall.copy(color = textColor))
                }
            }
            return@Box
        }
        // Below the 24 dp status row, centred in the room that is left. Short tiles (2+ rows on a
        // phone) get a smaller bulb and a name that shrinks, so the name is never cut off.
        Column(
            Modifier.fillMaxSize().padding(top = if (tiny) 0.dp else 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // Material Symbols: lit bulb (fill 1, in the lamp's light colour) or light_off when dark.
            LampBulb(
                on, tint, assigned,
                when {
                    tiny -> 18.dp
                    short -> 22.dp
                    compact -> 28.dp
                    else -> 40.dp
                },
            )
            VGap(if (tiny) 0.dp else if (short) Space.XS else Space.S)
            // Locked: invisible instead of gone, so the bulb stays where it is.
            Column(Modifier.alpha(if (enabled) 1f else 0f), horizontalAlignment = Alignment.CenterHorizontally) {
                val nameStyle = (if (tiny) type.labelMedium else if (compact || short) type.titleSmall else type.titleMedium)
                    .copy(color = textColor, textAlign = TextAlign.Center)
                TileName(slot.name, nameStyle, shrink = narrow || short, twoLines = narrow && !short)
                // The dimmed bulb already says "not assigned" where there is no room for the text.
                if (!assigned && !short) Text(
                    if (narrow) "Not set" else "Not assigned", style = type.labelSmall, color = scheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The lamp of a tile: a lit bulb in its light colour or a struck-through one. On the light theme it sits on a dark lens. */
@Composable
private fun LampBulb(on: Boolean, tint: Color, assigned: Boolean, size: Dp) {
    val lens = H4.LampPanel
    val offAlpha = when {
        lens != Color.Transparent -> if (assigned) 0.9f else 0.6f // the dark lens needs a lighter icon
        assigned -> 0.7f
        else -> 0.3f
    }
    Icon(
        if (on) Sym.Lightbulb else Sym.LightOff, if (on) "Light on" else "Light off",
        tint = if (on) tint else H4.LampOffIcon.copy(alpha = offAlpha),
        modifier = Modifier.size(size)
            .drawBehind { if (lens != Color.Transparent) drawCircle(lens, this.size.minDimension * if (size < 20.dp) SMALL_LENS else LENS) },
    )
}

/** Radius of the lens behind a bulb, as a part of the bulb's size. */
private const val LENS = 0.66f

/** The same in the smallest tiles, where the name is right under the bulb. */
private const val SMALL_LENS = 0.56f

/**
 * Name of a lamp. Too long: first smaller ([shrink], down to 10 sp), then over two lines where there is
 * room, and else cut in the middle, so the first and the last letters stay: names often differ only there.
 */
@Composable
private fun TileName(name: String, style: TextStyle, shrink: Boolean = true, twoLines: Boolean = false) {
    // Own fitting: automatic text sizes stop at the first size that can be cut in the middle.
    BoxWithConstraints(contentAlignment = Alignment.Center) {
        val measurer = rememberTextMeasurer()
        val width = constraints.maxWidth
        val lines = if (twoLines) 2 else 1
        val whole = remember(name, style, width, lines, shrink) {
            val sizes = if (shrink) style.fontSize.value.toInt() downTo MIN_NAME_SP else listOf(style.fontSize.value.toInt())
            sizes.map { style.copy(fontSize = it.sp) }.firstOrNull { s ->
                // Never break inside a word.
                name.split(" ").all { measurer.measure(it, s, maxLines = 1).size.width <= width } &&
                    !measurer.measure(name, s, maxLines = lines, constraints = Constraints(maxWidth = width)).hasVisualOverflow
            }
        }
        if (whole != null) Text(name, style = whole, maxLines = lines)
        else Text(
            name, style = if (shrink) style.copy(fontSize = MIN_NAME_SP.sp) else style,
            maxLines = 1, overflow = TextOverflow.MiddleEllipsis,
        )
    }
}

/** Smallest text size of a lamp name. */
private const val MIN_NAME_SP = 10

/** Pencil on a tile: the same icon size and the same distance from the edge in every grid. */
private val PencilIcon = 18.dp
private val PencilTouch = 40.dp
private val PencilEdge = 15.dp

/** Room for the dot and "100%" at the start of a wide, flat tile, with a gap after it. */
private val PercentRoom = 60.dp

/** Below this tile width (3+ columns on a phone) a lamp tile switches to its narrow layout. */
private val NarrowTile = 136.dp

/** Below this tile height (2+ rows on a phone) the bulb and name get smaller. */
private val ShortTile = 132.dp

/** Below this tile height there is no room for bulb above name: they sit side by side. */
private val FlatTile = 88.dp

/** Below this height the brightness would run through the bulb and the name of a narrow tile. */
private val PercentTile = 76.dp

/** Below this tile height not even the bulb fits: dot and name in one row. */
private val LowTile = 40.dp
