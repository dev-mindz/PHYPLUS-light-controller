package com.h4control.ui

import androidx.compose.foundation.background
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

/** One-time Material 3 card that lists the hidden gestures; "Got it" hides it for good. */
@Composable
internal fun GestureTips(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Gestures") },
        text = {
            Text(
                "Hold colour or brightness to slide · hold a preset to save · triple-tap the background " +
                    "for panic reset · hold the lock 3 s to lock",
            )
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Got it") } },
    )
}
