package com.h4control.ui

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
