package com.h4control.ui

import androidx.compose.foundation.background
import kotlin.math.roundToInt
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Setup-page section to pick the app's accent colour: a row of preset swatches plus a custom
 * colour picker. [current] is the stored ARGB (null = default amber); [onPick] gets null for the
 * default so a later change of the default reaches users who never picked one.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccentColorSetting(
    current: Int?,
    onPick: (Int?) -> Unit,
    top: Dp = Space.XL,
    /**
     * Hue / saturation / brightness while the custom dialog is open (null = closed). Owned by the
     * caller, above its portrait / landscape layouts, so a rotation keeps the dialog and its colour.
     */
    editing: MutableState<List<Float>?> = remember { mutableStateOf(null) },
) {
    val currentColor = current?.let { Color(it) } ?: DefaultAccent
    val isPreset = AccentPresets.any { it.second.toArgb() == currentColor.toArgb() }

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
        ) {
            val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(currentColor.toArgb(), it) }
            editing.value = listOf(hsv[0], hsv[1].coerceAtLeast(0.2f), hsv[2].coerceAtLeast(0.5f))
        }
    }
    editing.value?.let { (h, sv, v) ->
        CustomAccentDialog(
            hue = h, sat = sv, value = v,
            onChange = { nh, ns, nv -> editing.value = listOf(nh, ns, nv) },
            onUse = { onPick(it.toArgb()); editing.value = null },
            onDismiss = { editing.value = null },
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
            .size(48.dp)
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
            selected -> Icon(Sym.Check, null, tint = check, modifier = Modifier.size(20.dp))
            plus -> Icon(Sym.Add, null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
    }
}

/**
 * Hue / saturation / brightness picker (Material 3 dialog): a tonal preview card with the hex and a
 * real filled button in the colour, then three sliders whose tracks show the colour range they
 * pick from.
 */
@Composable
private fun CustomAccentDialog(
    hue: Float,
    sat: Float,
    value: Float,
    onChange: (hue: Float, sat: Float, value: Float) -> Unit,
    onUse: (Color) -> Unit,
    onDismiss: () -> Unit,
) {
    fun hsvColor(h: Float, s: Float, v: Float) = Color(android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)))
    val picked = hsvColor(hue, sat, value)
    val hex = "#%06X".format(picked.toArgb() and 0xFFFFFF)
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(Corner.XL),
        containerColor = scheme.surfaceContainerHigh,
        title = { Text("Custom accent colour") },
        text = {
            // M3: dialog content scrolls when it does not fit (landscape phones).
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.L))
                        .background(scheme.surfaceContainerHighest).padding(Space.L),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(48.dp).clip(CircleShape).background(picked))
                    Gap(Space.L)
                    Column(Modifier.weight(1f)) {
                        Text(hex, style = type.titleMedium, color = scheme.onSurface)
                        Text("Preview", style = type.bodySmall, color = scheme.onSurfaceVariant)
                    }
                    Button(
                        onClick = {},
                        colors = ButtonDefaults.buttonColors(containerColor = picked, contentColor = contentColorOn(picked)),
                    ) { Text("Button") }
                }
                PickerSlider(
                    "Hue", "${hue.roundToInt()}°", hue / 360f, picked,
                    track = (0..6).map { hsvColor(it * 60f % 360f, 1f, 1f) },
                    top = Space.L,
                ) { onChange(it * 360f, sat, value) }
                PickerSlider(
                    "Saturation", "${(sat * 100).roundToInt()} %", sat, picked,
                    track = listOf(hsvColor(hue, 0f, value), hsvColor(hue, 1f, value)),
                ) { onChange(hue, it.coerceAtLeast(0.05f), value) }
                PickerSlider(
                    "Brightness", "${(value * 100).roundToInt()} %", value, picked,
                    track = listOf(hsvColor(hue, sat, 0.35f), hsvColor(hue, sat, 1f)),
                ) { onChange(hue, sat, it.coerceAtLeast(0.35f)) }
                SupportingText(
                    "Very dark colours are limited so buttons stay readable on the dark background.",
                    Modifier.padding(top = Space.S),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onUse(picked) }) { Text("Use") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** One picker slider: title + value, and a slider whose track is the [track] gradient. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickerSlider(
    label: String,
    shown: String,
    value: Float,
    color: Color,
    track: List<Color>,
    top: Dp = Space.M,
    onChange: (Float) -> Unit,
) {
    SectionHeader(label, supporting = shown, top = top)
    val state = remember { SliderState(value = value) }
    state.value = value
    Slider(
        state = state,
        onValueChange = onChange,
        modifier = Modifier.semantics { contentDescription = label },
        thumb = { _ ->
            Box(
                Modifier.size(28.dp).clip(CircleShape).background(Color.White).padding(3.dp)
                    .clip(CircleShape).background(color),
            )
        },
        track = { _ ->
            Box(Modifier.fillMaxWidth().height(16.dp).clip(CircleShape).background(Brush.horizontalGradient(track)))
        },
    )
}
