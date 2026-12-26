package com.h4control.ui

import androidx.compose.foundation.background
import kotlin.math.roundToInt
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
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

    SectionHeader("Accent color", top = top)
    SupportingText(
        "Color of buttons, switches and highlights. Lamp colors on screen stay true.",
        Modifier.padding(bottom = Space.M),
    )
    // Two full rows of five, spread over the width: both start and end on the margin line.
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(Space.M),
        maxItemsInEachRow = (AccentPresets.size + 1) / 2,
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
                HueRing,
            ),
            selected = !isPreset,
            check = OnHueRing,
            label = "Custom color",
            plus = isPreset,
        ) {
            val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(currentColor.toArgb(), it) }
            editing.value = hsv.toList()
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
            plus -> Icon(Sym.Add, null, tint = OnHueRing, modifier = Modifier.size(22.dp))
        }
    }
}

/**
 * Hue / saturation / brightness picker (Material 3 dialog): the colour with its code and an example
 * button on top (the code can be typed; a wrong one turns the field red and disables Use), then three sliders whose tracks show the colour range they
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
    // What the field shows. The sliders rewrite it, so a valid code is always the picked colour itself,
    // without the rounding of a trip through hue / saturation / brightness.
    var code by remember { mutableStateOf(colorCode(hsvColor(hue, sat, value).toArgb())) }
    val typed = parseColorCode(code)
    val tooDark = typed != null && isTooDark(typed)
    val picked = if (typed != null && !tooDark) Color(typed) else hsvColor(hue, sat, value)
    fun slide(h: Float, s: Float, v: Float) {
        code = colorCode(hsvColor(h, s, v).toArgb())
        onChange(h, s, v)
    }
    val focus = LocalFocusManager.current
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(Corner.XL),
        containerColor = scheme.surfaceContainerHigh,
        title = { Text("Custom accent color") },
        text = {
            // M3: dialog content scrolls when it does not fit (landscape phones).
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(picked)
                        .then(if (BeamColors.dark) Modifier else Modifier.border(1.dp, scheme.outline, CircleShape)))
                    Gap(Space.M)
                    OutlinedTextField(
                        value = code,
                        onValueChange = { text ->
                            code = text.filterNot { it.isWhitespace() }.uppercase().take(7)
                            parseColorCode(code)?.takeUnless(::isTooDark)?.let { argb ->
                                val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(argb, it) }
                                onChange(hsv[0], hsv[1], hsv[2])
                            }
                        },
                        label = { Text("Color code", maxLines = 1) },
                        isError = typed == null || tooDark,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                        // Fixed: room for the code, and the rest of the row stays put while typing.
                        modifier = Modifier.width(128.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = {},
                        contentPadding = PaddingValues(horizontal = Space.L),
                        colors = ButtonDefaults.buttonColors(containerColor = accentFillOf(picked), contentColor = contentColorOn(accentFillOf(picked))),
                    ) { Text("Button", maxLines = 1) }
                }
                if (typed == null || tooDark) {
                    Text(
                        if (tooDark) "Too dark to read in the dark theme." else "Use # and 6 characters: 0-9 and A-F, like #FACC15.",
                        style = type.bodySmall, color = scheme.error, modifier = Modifier.padding(top = Space.XS),
                    )
                }
                PickerSlider(
                    "Hue", "${hue.roundToInt()}°", hue / 360f, picked,
                    track = (0..6).map { hsvColor(it * 60f % 360f, 1f, 1f) },
                    top = Space.L,
                ) { slide(it * 360f, sat, value) }
                PickerSlider(
                    "Saturation", "${(sat * 100).roundToInt()}%", sat, picked,
                    track = listOf(hsvColor(hue, 0f, value), hsvColor(hue, 1f, value)),
                ) { slide(hue, it, value) }
                PickerSlider(
                    "Brightness", "${(value * 100).roundToInt()}%", value, picked,
                    track = listOf(hsvColor(hue, sat, 0f), hsvColor(hue, sat, 1f)),
                ) { slide(hue, sat, it.coerceAtLeast(MIN_ACCENT_VALUE)) }
                SupportingText(
                    "Very dark colors are limited so buttons stay readable in the dark theme.",
                    Modifier.padding(top = Space.S),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onUse(picked) }, enabled = typed != null && !tooDark) { Text("Use") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Darkest accent (HSV value) that still reads on the near-black background. */
private const val MIN_ACCENT_VALUE = 0.35f

/** "#RRGGBB" of a colour. */
internal fun colorCode(argb: Int): String = "#%06X".format(argb and 0xFFFFFF)

/** Opaque ARGB of a typed "#RRGGBB" (the # may be left out), or null when it is not a colour code. */
internal fun parseColorCode(text: String): Int? =
    text.removePrefix("#").takeIf { hex -> hex.length == 6 && hex.all { it in '0'..'9' || it in 'A'..'F' || it in 'a'..'f' } }
        ?.let { it.toInt(16) or (0xFF shl 24) }

/** Darker than the brightness slider allows. */
internal fun isTooDark(argb: Int): Boolean =
    maxOf(argb shr 16 and 0xFF, argb shr 8 and 0xFF, argb and 0xFF) < (MIN_ACCENT_VALUE * 255).toInt()

/**
 * One picker slider: title + value, and the Material 3 Expressive slider (split track, bar handle,
 * stop dot) painted with the [track] gradient. The shape is the default M3 track: it is drawn as a
 * mask (active and stop dot opaque, inactive faint) and the gradient fills it, so the colour next to
 * the handle is always the picked one.
 */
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
    val interaction = remember { MutableInteractionSource() }
    val mask = SliderDefaults.colors(activeTrackColor = Opaque, inactiveTrackColor = Opaque.copy(alpha = 0.4f))
    Slider(
        state = state,
        onValueChange = onChange,
        modifier = Modifier.semantics { contentDescription = label },
        interactionSource = interaction,
        thumb = { SliderDefaults.Thumb(interaction, isVertical = false, colors = SliderDefaults.colors(thumbColor = accentFillOf(color))) },
        track = {
            SliderDefaults.Track(
                it,
                Modifier
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(Brush.horizontalGradient(track), blendMode = BlendMode.SrcIn)
                    },
                colors = mask,
            )
        },
    )
}
