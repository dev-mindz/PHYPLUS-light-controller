package com.h4control.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Setup-page section to pick the app's accent colour: a row of preset swatches plus a custom
 * colour picker. [current] is the stored ARGB (null = default amber); [onPick] gets null for the
 * default so a later change of the default reaches users who never picked one.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccentColorSetting(current: Int?, onPick: (Int?) -> Unit, top: androidx.compose.ui.unit.Dp = Space.XL) {
    val currentColor = current?.let { Color(it) } ?: DefaultAccent
    val isPreset = AccentPresets.any { it.second.toArgb() == currentColor.toArgb() }
    var customOpen by remember { mutableStateOf(false) }

    SectionHeader("Accent colour", top = top)
    SupportingText(
        "Colour of buttons, switches and highlights. Lamp colours on screen stay true.",
        Modifier.padding(bottom = Space.M),
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Space.M),
        verticalArrangement = Arrangement.spacedBy(Space.M),
    ) {
        AccentPresets.forEach { (name, color) ->
            Swatch(
                fill = Brush.linearGradient(listOf(color, color)),
                selected = color.toArgb() == currentColor.toArgb(),
                check = contentColorOn(color),
                label = name,
            ) { onPick(if (color == DefaultAccent) null else color.toArgb()) }
        }
        Swatch(
            fill = Brush.sweepGradient(
                listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red),
            ),
            selected = !isPreset,
            check = Color.White,
            label = "Custom colour",
            plus = isPreset,
        ) { customOpen = true }
    }
    if (customOpen) {
        CustomAccentDialog(
            start = currentColor,
            onUse = { onPick(it.toArgb()); customOpen = false },
            onDismiss = { customOpen = false },
        )
    }
}

@Composable
private fun Swatch(
    fill: Brush,
    selected: Boolean,
    check: Color,
    label: String,
    plus: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .border(if (selected) 3.dp else 1.dp, if (selected) H4.Text else H4.Border, CircleShape)
            .padding(if (selected) 5.dp else 0.dp)
            .clip(CircleShape)
            .background(fill)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        when {
            selected -> Icon(Icons.Filled.Check, null, tint = check, modifier = Modifier.size(20.dp))
            plus -> Icon(Icons.Filled.Add, null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
    }
}

/** Hue / saturation / brightness picker with a live preview of a filled button. */
@Composable
private fun CustomAccentDialog(start: Color, onUse: (Color) -> Unit, onDismiss: () -> Unit) {
    val hsv = remember {
        FloatArray(3).also { android.graphics.Color.colorToHSV(start.toArgb(), it) }
    }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var sat by remember { mutableFloatStateOf(hsv[1].coerceAtLeast(0.2f)) }
    var value by remember { mutableFloatStateOf(hsv[2].coerceAtLeast(0.5f)) }
    val picked = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value)))
    val hex = "#%06X".format(picked.toArgb() and 0xFFFFFF)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Custom accent colour") },
        text = {
            // M3: dialog content scrolls when it does not fit (landscape phones).
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(picked))
                    Spacer(Modifier.size(12.dp))
                    Text(hex, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = {},
                        colors = ButtonDefaults.buttonColors(
                            containerColor = picked, contentColor = contentColorOn(picked),
                        ),
                    ) { Text("Preview") }
                }
                Spacer(Modifier.height(16.dp))
                PickerSlider("Hue", hue / 360f, picked, rainbow = true) { hue = it * 360f }
                PickerSlider("Saturation", sat, picked) { sat = it.coerceAtLeast(0.05f) }
                PickerSlider("Brightness", value, picked) { value = it.coerceAtLeast(0.35f) }
                SupportingText(
                    "Very dark colours are limited so buttons stay readable on the dark background.",
                    Modifier.padding(top = Space.XS),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onUse(picked) }) { Text("Use") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun PickerSlider(label: String, value: Float, color: Color, rainbow: Boolean = false, onChange: (Float) -> Unit) {
    Text(label, style = MaterialTheme.typography.labelLarge, color = H4.Muted, modifier = Modifier.padding(top = 6.dp))
    if (rainbow) {
        Box(
            Modifier.fillMaxWidth().padding(top = 6.dp).height(6.dp).clip(CircleShape).background(
                Brush.horizontalGradient(
                    listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red),
                ),
            ),
        )
    }
    Slider(
        value = value,
        onValueChange = onChange,
        colors = SliderDefaults.colors(thumbColor = color, activeTrackColor = color),
    )
}
