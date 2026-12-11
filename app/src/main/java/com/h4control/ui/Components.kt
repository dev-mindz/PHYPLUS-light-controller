package com.h4control.ui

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
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Material 3 single-choice segmented button row. [selected] -1 = none selected.
 * No check icon: the labels are short and need the room.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BeamSegmented(
    options: List<String>,
    selected: Int,
    modifier: Modifier = Modifier.fillMaxWidth(),
    height: Dp = 48.dp,
    onSelect: (Int) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(modifier.height(height)) {
        options.forEachIndexed { i, label ->
            SegmentedButton(
                selected = i == selected,
                onClick = { onSelect(i) },
                shape = SegmentedButtonDefaults.itemShape(index = i, count = options.size),
                modifier = Modifier.fillMaxHeight(),
                icon = {},
            ) { Text(label, style = androidx.compose.material3.MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** One toggle in a [BeamToggleGroup]. */
class GroupToggle(
    val label: String,
    val checked: Boolean,
    val icon: (@Composable () -> Unit)? = null,
    val onChange: (Boolean) -> Unit,
)

/**
 * Material 3 connected button group of independent (multi-select) toggle buttons, as in
 * m3.material.io/components/button-groups: 2 dp gaps, fully round outer corners, small inner
 * corners, and a checked button morphs to fully round with the primary fill. Built by hand because
 * the Compose ButtonGroup / ToggleButton APIs need a newer material3 than this project's BOM.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BeamToggleGroup(
    items: List<GroupToggle>,
    modifier: Modifier = Modifier.fillMaxWidth(),
    height: Dp = 48.dp,
) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier.height(height), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        items.forEachIndexed { i, item ->
            val full = height / 2
            val inner = 8.dp
            val start by animateDpAsState(if (i == 0 || item.checked) full else inner, spring(stiffness = Spring.StiffnessMediumLow), label = "start")
            val end by animateDpAsState(if (i == items.lastIndex || item.checked) full else inner, spring(stiffness = Spring.StiffnessMediumLow), label = "end")
            val bg by animateColorAsState(if (item.checked) scheme.primary else scheme.surfaceContainerHighest, label = "bg")
            val fg by animateColorAsState(if (item.checked) scheme.onPrimary else scheme.onSurfaceVariant, label = "fg")
            Surface(
                checked = item.checked,
                onCheckedChange = item.onChange,
                // Longer labels get a little more room so nothing is cut.
                modifier = Modifier.weight(item.label.length + 6f).fillMaxHeight(),
                shape = RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end),
                color = bg,
                contentColor = fg,
            ) {
                Row(
                    Modifier.padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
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
}
