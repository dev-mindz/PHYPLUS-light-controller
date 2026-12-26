package com.h4control.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.h4control.effects.MORSE_TITLE

/**
 * Material 3 spacing scale (4 dp base, 8 dp grid). Use these instead of loose dp values so
 * every screen has the same rhythm.
 */
object Space {
    val XS = 4.dp
    val S = 8.dp
    val M = 12.dp
    val L = 16.dp
    val XL = 24.dp
    val XXL = 32.dp

    /** Horizontal margin of every screen (compact window). */
    val Screen = 16.dp

    /** Gap between tiles / buttons in a row or grid. */
    val Gutter = 8.dp
}

@Composable
fun Gap(w: Dp) = Spacer(Modifier.width(w))

@Composable
fun VGap(h: Dp) = Spacer(Modifier.height(h))

/**
 * Section title of a screen: title-small text, optional supporting text on the right
 * (e.g. "Hold to slide"). Gives the section above it room to breathe.
 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    /** Gesture hint ("Hold to slide"): shown on the right only in debug mode. */
    hint: String? = null,
    top: Dp = Space.XL,
    /** False fades the title and the hint like the controls under it. */
    enabled: Boolean = true,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().padding(top = top, bottom = Space.S).alpha(if (enabled) 1f else 0.4f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val right = supporting ?: hint?.takeIf { LocalShowHints.current }
        // The title never shrinks; the supporting text takes what is left and is cut if needed.
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Spacer(Modifier.width(Space.M))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            if (right != null) {
                Text(
                    right,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                )
            }
        }
        trailing?.invoke(this)
    }
}

/**
 * Material 3 corner-radius tokens (shape scale incl. the Expressive "increased" steps). Use these
 * instead of dp literals so every corner in the app comes from one scale.
 */
object Corner {
    val XS = 4.dp          // extra-small
    val S = 8.dp           // small: inner corners of connected button groups
    val M = 12.dp          // medium: pressed tiles
    val L = 16.dp          // large: cards, selected toggle tiles
    val LI = 20.dp         // large increased
    val XL = 28.dp         // extra-large: lamp tiles, pads, dialogs
    val XLI = 32.dp        // extra-large increased: toggle tiles at rest
}

/**
 * True when explanation texts are shown. The owner wants a clean UI: help texts, tile subtitles and
 * gesture hints only appear while debug mode is on. Provided in MainActivity from the config.
 */
val LocalShowHints = compositionLocalOf { false }

/** True when explanation texts are shown (debug mode). */
@Composable
fun showHints(): Boolean = LocalShowHints.current

/**
 * Body-small helper text in on-surface-variant. Only shown in debug mode, unless [always]
 * (errors and live status that the user needs to act on).
 */
@Composable
fun SupportingText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    always: Boolean = false,
) {
    if (always || LocalShowHints.current) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = color, modifier = modifier)
    }
}

/** Filled Material 3 card (surface container) with 16 dp padding. */
@Composable
fun GroupCard(
    modifier: Modifier = Modifier,
    padding: Dp = Space.L,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) { Column(Modifier.padding(padding), verticalArrangement = Arrangement.Top, content = content) }
}

/**
 * Small top app bar used by every full screen. Insets are already applied by the activity,
 * so the bar adds none of its own.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BeamTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) { Icon(Sym.ArrowBack, "Back") }
            }
        },
        actions = actions,
        windowInsets = WindowInsets(0, 0, 0, 0),
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
        ),
    )
}

/**
 * Line between a pinned part (title bar, tabs) and the content that scrolls under it. Only visible once
 * one of [scrolls] is away from its top, like the line under the preview card in the effects sheet.
 */
@Composable
fun ScrollEdge(vararg scrolls: ScrollableState) {
    val edge by animateFloatAsState(if (scrolls.any { it.canScrollBackward }) 1f else 0f, label = "edge")
    HorizontalDivider(Modifier.graphicsLayer { alpha = edge }, color = MaterialTheme.colorScheme.outlineVariant)
}

/**
 * Sentence case for names stored in capitals ("WIG-WAG" → "Wig-wag", "BASS + HATS" → "Bass + hats"),
 * as Material 3 labels use. Abbreviations stay in capitals (SOS, HW); ordinary short words do not
 * ("CENTER OUT" → "Center out", "RAPID STROBE" → "Rapid strobe"). So does the text of a Morse message.
 */
fun displayName(s: String): String =
    if (s.startsWith(MORSE_TITLE)) "Morse · " + s.removePrefix(MORSE_TITLE)
    else s.split(" ").joinToString(" ") { w -> if (w in ABBREVIATIONS) w else w.lowercase() }
        .replaceFirstChar { it.uppercase() }

private val ABBREVIATIONS = setOf("SOS", "HW", "BBQ", "BLE", "LED", "PIN", "MAC")
