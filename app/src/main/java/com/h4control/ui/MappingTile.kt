package com.h4control.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.h4control.ble.LinkState
import com.h4control.data.Slot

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
    onBlink: () -> Unit,
) {
    val h = if (compact) 64.dp else 80.dp
    if (slot.mac == null) {
        Row(
            modifier
                .height(h)
                .clip(RoundedCornerShape(Corner.L))
                .background(if (targeted) H4.Accent.copy(alpha = 0.08f) else Color.Transparent)
                .drawBehind {
                    drawRoundRect(
                        color = if (targeted) H4.Accent else H4.Muted.copy(alpha = 0.6f),
                        cornerRadius = CornerRadius(Corner.L.toPx()),
                        style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
                    )
                }
                .clickable(onClick = onClick)
                .padding(start = Space.L),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                // One line, cut in the middle: device names like "KLightPlus117A2B" are one long word
                // and lamps often differ only at the end. The full name is in the rename dialog.
                Text(slot.name, style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                    color = H4.Text, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                Text(if (targeted) "Pick a device below" else "Tap to assign", color = if (targeted) H4.Accent else H4.Muted,
                    style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onEdit) { Icon(Sym.Edit, "Rename", tint = H4.Muted) }
        }
    } else {
        Row(
            modifier
                .height(h)
                .card(fill = if (targeted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable(onClick = onClick)
                .padding(start = Space.L, end = Space.XS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Dot(when (link) {
                LinkState.READY -> H4.Green
                LinkState.CONNECTING -> H4.Warn
                else -> H4.Red
            })
            Gap(Space.M)
            Column(Modifier.weight(1f)) {
                // One line, cut in the middle: device names like "KLightPlus117A2B" are one long word
                // and lamps often differ only at the end. The full name is in the rename dialog.
                Text(slot.name, style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                    color = H4.Text, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                Text(
                    when (blinkState) {
                        "connecting" -> "connecting…"
                        "blinking" -> "blinking…"
                        "failed" -> "blink failed"
                        else -> deviceName ?: ("…" + slot.mac.takeLast(5))
                    },
                    color = if (blinkState != null) H4.Accent else H4.Muted, style = MaterialTheme.typography.labelSmall,
                    maxLines = 1, overflow = TextOverflow.MiddleEllipsis,
                )
            }
            // No lamp / blink icon here (owner's choice): the list is obviously lamps and the name needs the room.
            // Blink stays in the lamp's edit dialog.
            IconButton(onClick = onEdit) {
                Icon(Sym.Edit, "Edit", tint = H4.Muted, modifier = Modifier.size(20.dp))
            }
        }
    }
}
