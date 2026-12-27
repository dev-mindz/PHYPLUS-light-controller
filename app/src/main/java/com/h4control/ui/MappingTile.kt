package com.h4control.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.h4control.ble.LinkState
import com.h4control.data.Slot

/**
 * One lamp of the grid in Settings. Tap = pick it for a device, hold = rename. An assigned tile can also
 * be dragged, so there the caller's [modifier] handles the hold; here it is only offered to TalkBack.
 * [compact] (3+ columns): no pencil and less padding, so the name fits; renaming is then the hold only.
 */
@Composable
internal fun MappingTile(
    slot: Slot,
    deviceName: String?,
    link: LinkState?,
    targeted: Boolean,
    compact: Boolean,
    blinkState: String?,
    modifier: Modifier,
    onClick: () -> Unit,
    onEdit: () -> Unit,
) {
    val h = if (compact) 64.dp else 80.dp
    val start = if (compact) Space.S else Space.L
    if (slot.mac == null) {
        Row(
            modifier
                .height(h)
                .clip(RoundedCornerShape(Corner.L))
                .background(if (targeted) H4.AccentFill.copy(alpha = 0.08f) else Color.Transparent)
                .drawBehind {
                    drawRoundRect(
                        color = if (targeted) H4.AccentFill else H4.Muted.copy(alpha = 0.6f),
                        cornerRadius = CornerRadius(Corner.L.toPx()),
                        style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
                    )
                }
                .combinedClickable(onClick = onClick, onLongClick = onEdit, onLongClickLabel = "Rename")
                .padding(start = start, end = if (compact) start else 0.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TileTexts(
                name = slot.name,
                detail = when {
                    compact -> if (targeted) "Pick device" else "Assign"
                    targeted -> "Pick a device below"
                    else -> "Tap to assign"
                },
                detailColor = if (targeted) H4.Accent else H4.Muted,
                compact = compact,
                modifier = Modifier.weight(1f),
            )
            if (!compact) Pencil("Rename", onEdit)
        }
    } else {
        val dot: @Composable () -> Unit = {
            Dot(when (link) {
                LinkState.READY -> H4.Green
                LinkState.CONNECTING -> H4.Warn
                else -> H4.Red
            })
        }
        Row(
            modifier
                .height(h)
                .card(fill = if (targeted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                .semantics { onLongClick("Rename") { onEdit(); true } }
                .clickable(onClick = onClick)
                .padding(start = start, end = if (compact) start else 0.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!compact) {
                dot()
                Gap(Space.M)
            }
            TileTexts(
                name = slot.name,
                detail = when (blinkState) {
                    "connecting" -> "connecting…"
                    "blinking" -> "blinking…"
                    "failed" -> "blink failed"
                    else -> deviceName ?: ("…" + slot.mac.takeLast(5))
                },
                detailColor = if (blinkState != null) H4.Accent else H4.Muted,
                compact = compact,
                modifier = Modifier.weight(1f),
                dot = if (compact) dot else null,
            )
            // No lamp / blink icon here (owner's choice): the list is obviously lamps and the name needs the room.
            // Blink stays in the lamp's edit dialog.
            if (!compact) Pencil("Edit", onEdit)
        }
    }
}

/** Same size and distance to the tile's edge as on the main screen (18 dp, 15 dp from the edge). */
@Composable
private fun Pencil(description: String, onClick: () -> Unit) = IconButton(onClick = onClick) {
    Icon(Sym.Edit, description, tint = H4.Muted, modifier = Modifier.size(18.dp))
}

/**
 * Name and a small line under it. One line each, cut in the middle: device names like "KLightPlus117A2B"
 * are one long word and lamps often differ only at the end. The full name is in the rename dialog.
 * [compact]: centred with the link [dot] before the name, and the text shrinks before it is cut.
 */
@Composable
private fun TileTexts(
    name: String,
    detail: String,
    detailColor: Color,
    compact: Boolean,
    modifier: Modifier,
    dot: (@Composable () -> Unit)? = null,
) {
    val type = MaterialTheme.typography
    if (!compact) {
        Column(modifier) {
            Text(name, style = type.titleMedium, color = H4.Text, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
            Text(detail, style = type.labelSmall, color = detailColor, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        }
        return
    }
    @Composable
    fun shrinking(text: String, style: TextStyle, color: Color) = BasicText(
        text, style = style.copy(color = color), maxLines = 1, overflow = TextOverflow.MiddleEllipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = style.fontSize),
    )
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.XS)) {
            dot?.invoke()
            shrinking(name, type.titleSmall, H4.Text)
        }
        shrinking(detail, type.labelSmall, detailColor)
    }
}
