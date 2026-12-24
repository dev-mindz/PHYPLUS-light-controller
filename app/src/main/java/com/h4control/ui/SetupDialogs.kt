package com.h4control.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.h4control.ble.DEFAULT_KINGTO_PIN
import com.h4control.data.Slot

/** Rename / reassign / unassign one light. Used from the main grid (long-press) and setup. */
@Composable
fun TileEditDialog(
    slot: Slot,
    deviceName: String?,
    blinkState: String?,
    onBlink: () -> Unit,
    onRename: (String?) -> Unit,
    onReassign: () -> Unit,
    onUnassign: () -> Unit,
    onDismiss: () -> Unit,
) {
    // Starts with the current name, so it can be edited instead of retyped.
    var name by remember(slot.index) { mutableStateOf(slot.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Light: ${slot.name}") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(24) },
                    label = { Text("Name") },
                    singleLine = true,
                )
                Spacer(Modifier.height(10.dp))
                if (slot.mac == null) {
                    Text("No device assigned", style = MaterialTheme.typography.bodyMedium, color = H4.Muted)
                } else {
                    Text("Device: ${deviceName ?: "(name unknown)"}", style = MaterialTheme.typography.bodyLarge)
                    Text(slot.mac, style = MaterialTheme.typography.bodySmall, color = H4.Muted)
                    Spacer(Modifier.height(8.dp))
                    BlinkButton(blinkState, onBlink)
                }
                Row(Modifier.padding(top = 8.dp).textOnStartEdge()) {
                    TextButton(onClick = onReassign) { Text(if (slot.mac == null) "Assign device" else "Reassign") }
                    if (slot.mac != null) TextButton(onClick = onUnassign) { Text("Unassign", color = H4.Red) }
                }
            }
        },
        confirmButton = {
            // Unchanged default name stays a default (it follows the grid position); blank = default.
            TextButton(onClick = {
                onRename(name.trim().takeUnless { it.isBlank() || (!slot.customName && it == slot.name) })
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Enter the 4-digit code of a Kingto lamp that was locked (e.g. with the LightsUp or DRIVELIGHT app). */
@Composable
internal fun KingtoPinDialog(
    current: String?,
    rejected: Boolean,
    onSave: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var pin by rememberSaveable { mutableStateOf(current ?: "") }
    val valid = pin.isEmpty() || (pin.length == 4 && pin.all { it.isDigit() })
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Lamp PIN") },
        text = {
            Column {
                Text(
                    "Kingto lamps can be locked with a 4-digit code. If yours is locked, enter its code here. " +
                        "Leave empty for the default code $DEFAULT_KINGTO_PIN.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (rejected) {
                    Spacer(Modifier.height(6.dp))
                    Text("The lamp rejected the current code.", color = H4.Red, style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = pin,
                    onValueChange = { v -> pin = v.filter { it.isDigit() }.take(4) },
                    placeholder = { Text(DEFAULT_KINGTO_PIN) },
                    label = { Text("PIN (4 digits)") },
                    singleLine = true,
                    isError = !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(pin.ifEmpty { null }) }, enabled = valid) {
                Text("Save & send")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
