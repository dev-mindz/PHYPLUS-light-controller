package com.h4control.ui

import androidx.compose.foundation.ExperimentalFoundationApi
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
import kotlin.math.abs
import kotlin.math.roundToInt

/** Four user presets: tap = apply, hold = "save the current light here?" (OK / CANCEL). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PresetRow(
    presets: List<Preset?>,
    current: Map<Int, SlotState>,
    enabled: Boolean,
    onApply: (Int) -> Unit,
    onSave: (Int) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    var confirm by remember { mutableStateOf<Int?>(null) }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        presets.forEachIndexed { n, p ->
            val states = p?.states?.filterKeys { it in current.keys }.orEmpty()
            val first = states.values.firstOrNull()
            val mixed = states.values.distinct().size > 1
            val active = p != null && states.isNotEmpty() && states.all { (i, s) ->
                current[i]?.let { c -> abs(c.color - s.color) < 0.5f && abs(c.brightness - s.brightness) < 0.5f } == true
            }
            Column(
                Modifier
                    .weight(1f)
                    .height(64.dp)
                    .card(
                        selected = active,
                        fill = if (active) Color(0xFF221D0B) else H4.Surface2,
                        borderColor = if (active) H4.Amber else H4.Border,
                    )
                    .combinedClickable(
                        enabled = enabled,
                        onClick = { onApply(n) },
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            confirm = n
                        },
                    )
                    .alpha(if (enabled) 1f else 0.4f)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (first != null) {
                        val c1 = lampColor(first.color)
                        val c2 = lampColor(states.values.last().color)
                        Box(
                            Modifier.size(12.dp).clip(CircleShape).background(
                                Brush.horizontalGradient(0.5f to c1, 0.5f to c2),
                            ).alpha(0.4f + 0.6f * first.brightness / 100f),
                        )
                        Gap(6.dp)
                    }
                    Text(
                        "P${n + 1}", color = if (active) H4.Amber else H4.Text,
                        fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    when {
                        first == null -> "empty"
                        mixed -> "mixed"
                        else -> "${kelvinOf(first.color)}K ${first.brightness.roundToInt()}%"
                    },
                    color = H4.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    confirm?.let { n ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            containerColor = H4.Surface,
            title = { Text("Save preset P${n + 1}?", color = H4.Text) },
            text = {
                Text(
                    "Saves the current colour and brightness of every light" +
                        (if (presets.getOrNull(n) != null) ", replacing what P${n + 1} holds now." else "."),
                    color = H4.Muted,
                )
            },
            confirmButton = {
                TextButton(onClick = { onSave(n); confirm = null }) { Text("OK", color = H4.Amber) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("CANCEL", color = H4.Muted) } },
        )
    }
}
