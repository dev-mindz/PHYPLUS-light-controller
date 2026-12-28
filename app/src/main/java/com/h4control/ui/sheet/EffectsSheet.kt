@file:OptIn(ExperimentalMaterial3Api::class)

package com.h4control.ui.sheet

import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.h4control.audio.MusicInput
import com.h4control.effects.Morse
import com.h4control.ui.H4
import com.h4control.ui.BeamSnackbarHost
import com.h4control.ui.Corner
import com.h4control.ui.Gap
import com.h4control.ui.MainViewModel
import com.h4control.ui.SnackbarLayer
import com.h4control.ui.Space
import com.h4control.ui.Sym
import com.h4control.ui.VGap
import com.h4control.ui.card
import com.h4control.ui.icon
import com.h4control.ui.twoPane
import kotlinx.coroutines.flow.update

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EffectsSheet(
    vm: MainViewModel,
    onDismiss: () -> Unit,
    onEditCustom: (id: String?) -> Unit,
    onStartMusic: (MusicInput.Source) -> Unit,
) {
    val running by vm.running.collectAsStateWithLifecycle()
    val cfg by vm.config.collectAsStateWithLifecycle()
    // What the lamps really show: effect frames, otherwise their solid light (or off).
    val preview by vm.c.lampView.collectAsStateWithLifecycle()
    val multicolor by vm.multicolor.collectAsStateWithLifecycle()
    // Something drives lamps (an effect on any lamp, or the pads): Stop is the bright red then.
    val allRunning by vm.c.runningAll.collectAsStateWithLifecycle()
    val padsOn by vm.padMode.collectAsStateWithLifecycle()
    // Lamps switched off on the Morse tab also count: the red Stop brings their light back.
    val darkLamps by vm.c.darkLamps.collectAsStateWithLifecycle()
    val busy = allRunning.isNotEmpty() || padsOn || darkLamps.isNotEmpty()
    // Opens on the tab of what is running, otherwise on the tab that was open last time.
    var tab by rememberSaveable {
        mutableStateOf(
            vm.running.value?.let { r -> SHEET_TABS.indexOfFirst { it.owns(r, vm.padMode.value) }.takeIf { it >= 0 } }
                ?: vm.sheetTab.value.coerceIn(0, SHEET_TABS.lastIndex)
        )
    }
    val current = SHEET_TABS[tab]
    LaunchedEffect(tab) { vm.sheetTab.value = tab }
    val hasLights = cfg.slots.any { it.mac != null }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded), // opens fully, no half stop
        ),
        scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.25f), // keep the grid visible as live preview
        sheetMaxWidth = 1040.dp, // landscape: room for the two-pane layout
        // The handle is drawn inside the content, not as the sheet's dragHandle: M3 makes that slot
        // tappable (a tap collapses the sheet). Dragging down anywhere on the sheet still closes it.
        dragHandle = null,
    ) {
        // Full height on every tab, so switching tabs never makes the sheet jump.
        Column(Modifier.fillMaxWidth().fillMaxHeight().navigationBarsPadding()) {
            val low = LocalWindowInfo.current.containerDpSize.let { it.width > it.height }
            SheetHandle(low)
            PrimaryTabRow(
                selectedTabIndex = tab,
                containerColor = Color.Transparent,
                indicator = {
                    TabRowDefaults.PrimaryIndicator(
                        Modifier.tabIndicatorOffset(tab, matchContentSize = true), width = Dp.Unspecified, color = H4.AccentFill,
                    )
                },
            ) {
                SHEET_TABS.forEachIndexed { i, t ->
                    Tab(
                        selected = tab == i,
                        onClick = { tab = i },
                        text = { Text(t.label, style = MaterialTheme.typography.titleSmall, maxLines = 1) },
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        // Rounded press / focus state instead of a square block.
                        modifier = Modifier.padding(horizontal = Space.XS).clip(RoundedCornerShape(Corner.L)),
                    )
                }
            }
            val ctx = SheetContext(vm, cfg, preview, running, hasLights, multicolor, onEditCustom, onStartMusic)
            // The same preview card, same size and place, on every tab. It never scrolls.
            val previewCard: @Composable () -> Unit = { current.Preview(ctx) }
            // The tab's own settings: under the preview in landscape. In portrait the rest of them, after
            // what is pinned and in the drop-down, is at the top of the list.
            val side: @Composable ColumnScope.(landscape: Boolean) -> Unit = { landscape -> with(current) { Settings(ctx, landscape) } }
            val main: @Composable ColumnScope.(landscape: Boolean) -> Unit = { landscape -> with(current) { Body(ctx, landscape) } }
            // Stays on the current tab. On Pads the pads stay ready after the reset.
            val onStop = { if (current.stopResetsPads) vm.c.resetPads() else vm.stopEffect() }
            val stop: @Composable () -> Unit = {
                Button(
                    onClick = onStop,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    colors = stopColors(busy),
                ) {
                    Icon(Sym.Stop, null, Modifier.size(ButtonDefaults.IconSize))
                    Gap(ButtonDefaults.IconSpacing)
                    Text("Stop effects · normal lights", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                }
            }
            // Landscape: a tall, narrow Stop with the icon above the label, the height of the preview card.
            val stopCompact: @Composable () -> Unit = {
                Button(
                    onClick = onStop,
                    modifier = Modifier.width(88.dp).height(PreviewHeightLandscape),
                    shape = MaterialTheme.shapes.large,
                    contentPadding = PaddingValues(Space.XS),
                    colors = stopColors(busy),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Sym.Stop, null, Modifier.size(24.dp))
                        VGap(Space.XS)
                        Text("Stop", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    }
                }
            }
            // Scroll positions live out here, per tab, so turning the phone (portrait and landscape
            // are different layouts) keeps where you were.
            val tabScrolls = remember { mutableMapOf<Int, ScrollState>() }
            val sideScrolls = remember { mutableMapOf<Int, ScrollState>() }
            val panelScrolls = remember { mutableMapOf<Int, ScrollState>() }
            val listScroll = tabScrolls.getOrPut(tab) { ScrollState(0) }
            val sideScroll = sideScrolls.getOrPut(tab) { ScrollState(0) }
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).padding(horizontal = Space.Screen)) {
                if (twoPane) {
                    // Landscape: preview, the tab's settings and Stop on the left, the rest on the right.
                    val room = this@BoxWithConstraints.maxHeight - PreviewHeightLandscape - Space.S * 2 // under the preview
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(Space.XL)) {
                        Column(Modifier.weight(0.4f).fillMaxHeight()) {
                            VGap(Space.S)
                            // Stop sits next to the pinned preview: always on screen, never over the
                            // settings, whatever the screen height (S9 on its side).
                            Row(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                                Box(Modifier.weight(1f)) {
                                    CompositionLocalProvider(LocalPreviewHeight provides PreviewHeightLandscape) { previewCard() }
                                }
                                stopCompact()
                            }
                            VGap(Space.S)
                            Column(Modifier.weight(1f).verticalScroll(sideScroll)) {
                                CompositionLocalProvider(LocalSettingsRoom provides room) { side(true) }
                            }
                        }
                        Column(Modifier.weight(0.6f).fillMaxHeight()) {
                            // Same top as the preview in the left pane.
                            TabBody(current.scrolls, listScroll, bleedStart = 0.dp, top = Space.S) {
                                CompositionLocalProvider(LocalSettingsRoom provides room) { main(true) }
                            }
                        }
                    }
                } else Column(Modifier.fillMaxSize()) {
                    VGap(Space.M)
                    previewCard()
                    // The tab's toggles and its settings drop-down: in view while the list scrolls. A window
                    // too low for that (split screen) scrolls them along with the list.
                    val pinned = this@BoxWithConstraints.maxHeight >= MinPinnedHeight
                    val controls: @Composable ColumnScope.(room: Dp) -> Unit = { room ->
                        val panel = current.panel
                        with(current) { Pinned(ctx) }
                        if (panel != null) {
                            VGap(Space.S)
                            // Keyed on the tab: another tab's panel is not this one opening or closing.
                            key(tab) {
                                val open by vm.openPanels.collectAsStateWithLifecycle()
                                SettingsPanel(
                                    current.label,
                                    panel.summary(ctx),
                                    open = current.label in open,
                                    onToggle = { vm.openPanels.update { if (current.label in it) it - current.label else it + current.label } },
                                    room = room,
                                    scroll = panelScrolls.getOrPut(tab) { ScrollState(0) },
                                ) { with(panel) { Content(ctx) } }
                            }
                        }
                    }
                    BoxWithConstraints(Modifier.weight(1f)) {
                        val room = maxHeight
                        Column(Modifier.fillMaxSize()) {
                            val pinnedControls = pinned && current.panel != null
                            if (pinnedControls) {
                                VGap(Space.S)
                                controls(room - ControlHeight - PanelRowHeight - MinListHeight)
                            }
                            // Same gap under the preview on every tab, whether the controls are pinned or not.
                            TabBody(current.scrolls, listScroll, top = if (pinnedControls) Space.M else Space.S) {
                                if (!pinned && current.panel != null) {
                                    controls(Dp.Infinity)
                                    VGap(Space.M)
                                }
                                side(false)
                                main(false)
                            }
                        }
                    }
                    VGap(Space.M)
                    stop()
                    VGap(Space.M)
                }
                // Portrait: above Stop, which must stay within reach.
                BeamSnackbarHost(
                    SnackbarLayer.SHEET,
                    Modifier.align(Alignment.BottomCenter).padding(bottom = if (twoPane) 0.dp else 56.dp + Space.M),
                )
            }
        }
    }
}

/**
 * The part under the pinned preview: scrolls on every tab except Pads (the pads take all the
 * room that is left). Every tab has its own scroll position (kept across rotation).
 * [bleedStart]: how far the scroll divider runs past the content padding at the start; 0 in the
 * landscape pane, where the other pane is next to it. At the end it always reaches the sheet's edge.
 */
@Composable
private fun ColumnScope.TabBody(
    scrolls: Boolean,
    scroll: ScrollState,
    bleedStart: Dp = Space.Screen,
    /** Gap above the content. */
    top: Dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!scrolls) {
        Column(Modifier.weight(1f)) {
            VGap(top)
            content()
        }
    } else {
        // Tiles ignore a touch that only stops a moving list (see rememberScrollBusy).
        val busy = rememberScrollBusy(scroll)
        CompositionLocalProvider(LocalScrollBusy provides busy) {
            // Fixed gap under the preview: the list scrolls away below it, never flush against it.
            // Once the list is scrolled, a divider marks the edge (the M3 scroll edge: a flat line,
            // no gradient fade).
            val edge by animateFloatAsState(if (scroll.value > 0) 1f else 0f, label = "edge")
            Box(Modifier.fillMaxWidth().height(top), contentAlignment = Alignment.BottomCenter) {
                HorizontalDivider(Modifier.bleed(bleedStart, Space.Screen).alpha(edge), color = MaterialTheme.colorScheme.outlineVariant)
            }
            Column(Modifier.weight(1f).verticalScroll(scroll)) {
                content()
                VGap(Space.L)
            }
        }
    }
}

/** Portrait: lower than this (split screen) nothing but the preview stays pinned. */
private val MinPinnedHeight = 480.dp

/** What an open settings drop-down leaves for the list under it: a row of tiles, its title and the gaps. */
private val MinListHeight = 156.dp

/** Draws wider than the parent by [start] and [end], to reach the edge past the parent's padding. */
private fun Modifier.bleed(start: Dp, end: Dp) = layout { measurable, constraints ->
    val extraStart = start.roundToPx()
    val width = constraints.maxWidth + extraStart + end.roundToPx()
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.placeRelative(-extraStart, 0) }
}

/**
 * Stop: filled error red while something runs, otherwise the quieter errorContainer (M3: the
 * strongest colour only for the action that matters right now).
 */
@Composable
private fun stopColors(busy: Boolean) = MaterialTheme.colorScheme.let { sc ->
    ButtonDefaults.buttonColors(
        containerColor = if (busy) sc.error else sc.errorContainer,
        contentColor = if (busy) sc.onError else sc.onErrorContainer,
    )
}

/** M3 drag handle with a compact top margin (the default one wastes ~40 dp above the tabs). */
@Composable
private fun SheetHandle(low: Boolean) {
    Box(
        Modifier.fillMaxWidth().padding(top = if (low) Space.XS else Space.S, bottom = Space.XS),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(width = 32.dp, height = 4.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)),
        )
    }
}

/**
 * True while the list scrolls or flings, and for a moment after: a touch then only stops the
 * list and must not start an effect.
 */
internal val LocalScrollBusy = compositionLocalOf<() -> Boolean> { { false } }

@Composable
private fun rememberScrollBusy(scroll: ScrollState): () -> Boolean {
    val lastScroll = remember(scroll) { longArrayOf(0L) }
    LaunchedEffect(scroll) {
        snapshotFlow { scroll.isScrollInProgress }.collect { lastScroll[0] = SystemClock.uptimeMillis() }
    }
    return remember(scroll) {
        { scroll.isScrollInProgress || SystemClock.uptimeMillis() - lastScroll[0] < SCROLL_SETTLE_MS }
    }
}

private const val SCROLL_SETTLE_MS = 150L
