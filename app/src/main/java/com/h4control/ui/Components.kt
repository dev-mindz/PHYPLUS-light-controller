package com.h4control.ui

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.runtime.remember
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture

/**
 * Single choice from a few options, drawn as a Material 3 connected button group (the Expressive
 * replacement for segmented buttons): the chosen button is fully round with the accent fill.
 * [selected] -1 = none selected.
 */
@Composable
fun BeamSegmented(
    options: List<String>,
    selected: Int,
    modifier: Modifier = Modifier.fillMaxWidth(),
    height: Dp = 48.dp,
    /** Selected item in secondaryContainer instead of the accent: next to a filled main action. */
    tonal: Boolean = false,
    onSelect: (Int) -> Unit,
) = BeamToggleGroup(
    options.mapIndexed { i, label -> GroupToggle(label, i == selected) { onSelect(i) } },
    modifier,
    height,
    equalWidth = true,
    tonal = tonal,
)

/** One toggle in a [BeamToggleGroup]. */
class GroupToggle(
    val label: String,
    val checked: Boolean,
    val icon: (@Composable () -> Unit)? = null,
    /** Shown with a lock instead of its icon (colour toggles: hold to lock). */
    val locked: Boolean = false,
    /** Hold the button: this instead of a toggle (null = a hold is a normal press). */
    val onLongPress: (() -> Unit)? = null,
    val onChange: (Boolean) -> Unit,
)

/**
 * Material 3 connected button group of independent (multi-select) toggle buttons, as in
 * m3.material.io/components/button-groups: the official Expressive ToggleButton with the
 * connected leading / middle / trailing shapes, so a checked button morphs to fully round.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BeamToggleGroup(
    items: List<GroupToggle>,
    modifier: Modifier = Modifier.fillMaxWidth(),
    height: Dp = 48.dp,
    equalWidth: Boolean = false,
    tonal: Boolean = false,
    /** Only the icons, all as wide; TalkBack still reads the labels. A lock sits next to its icon. */
    iconOnly: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = ToggleButtonDefaults.colors(
        containerColor = scheme.surfaceContainerHighest,
        contentColor = scheme.onSurface,
        checkedContainerColor = if (tonal) scheme.secondaryContainer else H4.AccentFill,
        checkedContentColor = if (tonal) scheme.onSecondaryContainer else H4.OnAccentFill,
    )
    Row(modifier.height(height), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        items.forEachIndexed { i, item ->
            // The hold handler must survive the recomposition its own hold causes (lock icon on /
            // off): keyed on the latest lambda, a restart mid-touch let the release through as a
            // tap, so unlocking also switched the toggle.
            val hold = rememberUpdatedState(item.onLongPress)
            ToggleButton(
                checked = item.checked,
                onCheckedChange = item.onChange,
                // Longer labels get a little more room so nothing is cut.
                modifier = Modifier.weight(if (equalWidth || iconOnly) 1f else item.label.length + 6f).fillMaxHeight()
                    .holdInstead(hold, item.onLongPress != null, item.label)
                    .then(if (iconOnly) Modifier.semantics { contentDescription = item.label } else Modifier),
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    items.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = colors,
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                if (iconOnly) {
                    item.icon?.invoke()
                    if (item.locked) {
                        Spacer(Modifier.width(6.dp))
                        Icon(Sym.Lock, "locked", Modifier.size(16.dp))
                    }
                    return@ToggleButton
                }
                if (item.locked) {
                    Icon(Sym.Lock, "locked", Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                } else item.icon?.let {
                    it()
                    Spacer(Modifier.width(6.dp))
                }
                Text(item.label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * Shape of item [index] of [count] in a connected button group: fully round outer corners, 8 dp
 * inner corners, and a checked item morphs to fully round (spring).
 */
@Composable
fun connectedItemShape(index: Int, count: Int, checked: Boolean, height: Dp): RoundedCornerShape {
    val full = height / 2
    val inner = 8.dp
    val start by animateDpAsState(if (index == 0 || checked) full else inner, spring(stiffness = Spring.StiffnessMediumLow), label = "start")
    val end by animateDpAsState(if (index == count - 1 || checked) full else inner, spring(stiffness = Spring.StiffnessMediumLow), label = "end")
    return RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end)
}

/**
 * The look of a connected single-choice button group, without touch handling: for controls whose
 * parent handles the gestures (tap = preset, hold = slider, see HoldSlider). The chosen item is
 * fully round with the accent fill.
 */
@Composable
fun ConnectedGroupFace(
    count: Int,
    selected: Int,
    height: Dp,
    modifier: Modifier = Modifier.fillMaxSize(),
    /** For TalkBack: each item is a radio button that selects itself (the parent handles touch). */
    label: (Int) -> String = { "" },
    onSelect: ((Int) -> Unit)? = null,
    item: @Composable (index: Int, checked: Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (i in 0 until count) {
            val checked = i == selected
            val bg by animateColorAsState(if (checked) H4.AccentFill else scheme.surfaceContainerHighest, label = "bg")
            val fg by animateColorAsState(if (checked) H4.OnAccentFill else scheme.onSurface, label = "fg")
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(connectedItemShape(i, count, checked, height)).background(bg)
                    .semantics(mergeDescendants = true) {
                        role = Role.RadioButton
                        this.selected = checked
                        contentDescription = label(i)
                        onSelect?.let { sel -> onClick { sel(i); true } }
                    },
                contentAlignment = Alignment.Center,
            ) {
                CompositionLocalProvider(LocalContentColor provides fg) { item(i, checked) }
            }
        }
    }
}

/**
 * Keeps [content] at a readable phone-like width, centred at the top: at most 640 dp, or the M3
 * maximum of 1040 dp when the space is wider than tall (landscape uses two panes). Measured from
 * the space itself, so it is right from the first frame, also inside a dialog window.
 */
@Composable
fun MaxContentWidth(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = if (maxWidth > maxHeight) 1040.dp else 640.dp).fillMaxSize()) { content() }
    }
}

/** Landscape two-pane layout: wider than tall and at least 600 dp wide. */
val BoxWithConstraintsScope.twoPane: Boolean get() = maxWidth > maxHeight && maxWidth >= 600.dp

/**
 * M3 filter chip used as a single choice: a check icon when selected. Round, like every chip in the app.
 * Coloured like the button groups: the accent when selected, else white text.
 */
@Composable
fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (selected) {
            { Icon(Sym.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
        } else null,
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(
            labelColor = scheme.onSurface,
            selectedContainerColor = H4.AccentFill,
            selectedLabelColor = H4.OnAccentFill,
            selectedLeadingIconColor = H4.OnAccentFill,
        ),
        border = FilterChipDefaults.filterChipBorder(enabled = true, selected = selected, borderColor = scheme.outline),
    )
}

/**
 * Chips or small buttons that wrap onto the next line, with the same 8 dp gap across and down. Compose
 * normally reserves 48 dp of height for each one, which made the gap between two rows twice as big;
 * the area that takes a touch still reaches past the edge.
 */
@Composable
fun ChipFlow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        FlowRow(
            modifier,
            horizontalArrangement = Arrangement.spacedBy(Space.S),
            verticalArrangement = Arrangement.spacedBy(Space.S),
        ) { content() }
    }
}

/** Colours of a filled button: the accent with readable text on it. Give these to every filled [Button]. */
@Composable
fun accentButtonColors() = ButtonDefaults.buttonColors(containerColor = H4.AccentFill, contentColor = H4.OnAccentFill)

/** Switch whose track is the accent itself when on, also in the light theme. */
@Composable
fun accentSwitchColors() = SwitchDefaults.colors(checkedTrackColor = H4.AccentFill, checkedThumbColor = H4.OnAccentFill)

/** M3 outlined button with white text and the grey outline of "Blink" and the - / + buttons. */
@Composable
fun BeamOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = scheme.onSurface),
        border = BorderStroke(1.dp, scheme.outline),
        contentPadding = contentPadding,
        content = content,
    )
}

/**
 * For a text button at the start or end of a row: moves it out by its own 12 dp padding, so its text
 * (what you see) is on the margin line instead of its invisible edge.
 */
fun Modifier.textOnStartEdge(): Modifier = offset(x = (-12).dp)
fun Modifier.textOnEndEdge(): Modifier = offset(x = 12.dp)

/**
 * [-] value [+] with outlined icon buttons, and an optional [label] on the left (then the row
 * takes the width it is given). Used for flashes per burst, grid rows / columns and the custom
 * effect editor. The buttons look the same everywhere: white icon, grey outline, both faded at the
 * lowest / highest value. The + is a 40 dp circle in a 48 dp touch area: the buttons sit 4 dp out,
 * so the circle (what you see) ends on the margin line.
 */
@Composable
fun BeamStepper(
    value: String,
    canDec: Boolean,
    canInc: Boolean,
    onDec: () -> Unit,
    onInc: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    decDescription: String = "Fewer",
    incDescription: String = "More",
    valueStyle: TextStyle = MaterialTheme.typography.titleLarge,
    valueColor: Color = H4.Accent,
    valueWidth: Dp = 40.dp,
) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (label != null) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface, modifier = Modifier.weight(1f))
        }
        Row(Modifier.offset(x = Space.XS), verticalAlignment = Alignment.CenterVertically) {
            StepButton(onDec, canDec) { Icon(Sym.Remove, decDescription) }
            Text(value, style = valueStyle, color = valueColor, textAlign = TextAlign.Center, modifier = Modifier.width(valueWidth))
            StepButton(onInc, canInc) { Icon(Sym.Add, incDescription) }
        }
    }
}

@Composable
private fun StepButton(onClick: () -> Unit, enabled: Boolean, content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    OutlinedIconButton(
        onClick = onClick, enabled = enabled,
        // Explicit: Settings has no Surface around it, so the default content colour was black on black.
        colors = IconButtonDefaults.outlinedIconButtonColors(contentColor = scheme.onSurface),
        border = BorderStroke(1.dp, if (enabled) scheme.outline else scheme.outline.copy(alpha = 0.38f)),
        content = content,
    )
}

/**
 * M3 slider driven by an outside value, like the old `Slider(value, onValueChange)` overload
 * (deprecated in Material 3): the state is kept per range and follows [value] on every composition.
 */
@Composable
fun BeamSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    colors: SliderColors = SliderDefaults.colors(thumbColor = H4.AccentFill, activeTrackColor = H4.AccentFill),
) {
    val state = remember(valueRange) { SliderState(value = value, trackRange = valueRange) }
    state.value = value
    Slider(state = state, onValueChange = onValueChange, modifier = modifier, colors = colors)
}

/**
 * A hold (long press) on a button runs [onLongPress] and swallows the rest of that touch, so the
 * button does not also toggle on release. A short tap stays a normal click. TalkBack offers the
 * hold as a long-click action.
 */
private fun Modifier.holdInstead(onLongPress: State<(() -> Unit)?>, enabled: Boolean, label: String): Modifier =
    if (!enabled) this else this
        .semantics { onLongClick("Lock or unlock $label") { onLongPress.value?.invoke(); true } }
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                var released = false
                withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    waitForUpOrCancellation(PointerEventPass.Initial)
                    released = true
                }
                if (released) return@awaitEachGesture
                onLongPress.value?.invoke()
                // Eat the rest of this touch: the button underneath sees a cancelled press.
                do {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    ev.changes.forEach { it.consume() }
                } while (ev.changes.any { it.pressed })
            }
        }
