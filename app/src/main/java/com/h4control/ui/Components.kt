package com.h4control.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
) {
    val scheme = MaterialTheme.colorScheme
    val colors = ToggleButtonDefaults.colors(
        containerColor = scheme.surfaceContainerHighest,
        contentColor = scheme.onSurfaceVariant,
        checkedContainerColor = if (tonal) scheme.secondaryContainer else scheme.primary,
        checkedContentColor = if (tonal) scheme.onSecondaryContainer else scheme.onPrimary,
    )
    Row(modifier.height(height), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        items.forEachIndexed { i, item ->
            ToggleButton(
                checked = item.checked,
                onCheckedChange = item.onChange,
                // Longer labels get a little more room so nothing is cut.
                modifier = Modifier.weight(if (equalWidth) 1f else item.label.length + 6f).fillMaxHeight(),
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    items.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = colors,
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                item.icon?.let {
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
            val bg by animateColorAsState(if (checked) scheme.primary else scheme.surfaceContainerHighest, label = "bg")
            val fg by animateColorAsState(if (checked) scheme.onPrimary else scheme.onSurface, label = "fg")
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
