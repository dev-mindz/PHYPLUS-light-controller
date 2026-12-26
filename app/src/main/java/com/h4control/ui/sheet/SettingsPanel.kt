@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.h4control.ui.sheet

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.h4control.ui.Gap
import com.h4control.ui.Space
import com.h4control.ui.Sym

/** Height of the row that opens and closes a [SettingsPanel]. */
internal val PanelRowHeight = 48.dp

/**
 * A tab's settings behind one row (portrait): an expandable card. The row shows the current values
 * in short ([summary]) and an arrow; a tap opens the settings under it.
 * [room]: the most height the open settings may take; more than that scrolls inside the card, so the
 * list under it always keeps a row of tiles.
 */
@Composable
internal fun SettingsPanel(
    label: String,
    summary: String,
    open: Boolean,
    onToggle: () -> Unit,
    room: Dp,
    scroll: ScrollState,
    content: @Composable ColumnScope.() -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column {
            Surface(
                onClick = onToggle,
                modifier = Modifier.fillMaxWidth().height(PanelRowHeight).semantics {
                    contentDescription = "$label settings: $summary"
                    stateDescription = if (open) "Open" else "Closed"
                },
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Row(Modifier.padding(horizontal = Space.L), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Sym.Tune, null, Modifier.size(18.dp))
                    Gap(Space.M)
                    val style = MaterialTheme.typography.labelLarge
                    Text(
                        summary, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = style.fontSize),
                        modifier = Modifier.weight(1f),
                    )
                    Gap(Space.S)
                    val turn by animateFloatAsState(if (open) 180f else 0f, motion.defaultSpatialSpec(), label = "arrow")
                    Icon(Sym.KeyboardArrowDown, null, Modifier.size(24.dp).graphicsLayer { rotationZ = turn })
                }
            }
            AnimatedVisibility(
                open,
                enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
                exit = shrinkVertically(motion.defaultSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
            ) {
                Column(
                    Modifier.heightIn(max = room.coerceAtLeast(MinPanelHeight)).verticalScroll(scroll)
                        .padding(start = Space.L, end = Space.L, bottom = Space.S),
                    content = content,
                )
            }
        }
    }
}

/** An open panel shows at least this much, however low the window. */
private val MinPanelHeight = 96.dp
