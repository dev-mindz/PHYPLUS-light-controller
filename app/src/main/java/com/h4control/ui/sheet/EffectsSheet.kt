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
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.h4control.audio.MusicInput
import com.h4control.effects.Effect
import com.h4control.effects.Morse
import com.h4control.ui.Corner
import com.h4control.ui.Gap
import com.h4control.ui.MainViewModel
import com.h4control.ui.Space
import com.h4control.ui.Sym
import com.h4control.ui.VGap
import com.h4control.ui.card
import com.h4control.ui.icon
import com.h4control.ui.twoPane

private const val TAB_EFFECTS = 0
private const val TAB_PADS = 1
private const val TAB_MUSIC = 2
private const val TAB_MORSE = 3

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
            when (vm.running.value) {
                null -> vm.sheetTab.value
                Effect.MUSIC -> TAB_MUSIC
                Effect.MORSE -> TAB_MORSE
                else -> if (vm.padMode.value) TAB_PADS else TAB_EFFECTS
            }
        )
    }
    LaunchedEffect(tab) { vm.sheetTab.value = tab }
    val hasLights = cfg.slots.any { it.mac != null }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded), // opens fully, no half stop
        ),
        scrimColor = Color.Black.copy(alpha = 0.25f), // keep the grid visible as live preview
        sheetMaxWidth = 1040.dp, // landscape: room for the two-pane layout
        // The handle is drawn inside the content, not as the sheet's dragHandle: M3 makes that slot
        // tappable (a tap collapses the sheet). Dragging down anywhere on the sheet still closes it.
        dragHandle = null,
    ) {
        // Full height on every tab, so switching tabs never makes the sheet jump.
        Column(Modifier.fillMaxWidth().fillMaxHeight().navigationBarsPadding()) {
            SheetHandle()
            PrimaryTabRow(
                selectedTabIndex = tab,
                containerColor = Color.Transparent,
            ) {
                listOf("Effects", "Pads", "Music", "Morse").forEachIndexed { i, label ->
                    Tab(
                        selected = tab == i,
                        onClick = { tab = i },
                        text = { Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1) },
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        // Rounded press / focus state instead of a square block.
                        modifier = Modifier.padding(horizontal = Space.XS).clip(RoundedCornerShape(Corner.L)),
                    )
                }
            }
            // The same preview card, same size and place, on every tab. It never scrolls.
            val previewCard: @Composable () -> Unit = {
                if (tab == TAB_MUSIC) MusicPreviewCard(vm, cfg.rows, cfg.cols, preview, running)
                else EffectPreviewCard(vm, cfg.rows, cfg.cols, preview, running, hasLights, morseTab = tab == TAB_MORSE, padsTab = tab == TAB_PADS)
            }
            // The tab's own settings: under the preview in landscape, at the top of the list in portrait.
            val side: @Composable ColumnScope.(landscape: Boolean) -> Unit = { landscape ->
                when (tab) {
                    TAB_EFFECTS -> EffectSettings(vm, multicolor)
                    TAB_PADS -> PadsToggles(vm, landscape)
                    TAB_MUSIC -> MusicSource(vm, running, onStartMusic)
                    else -> {
                        SosButton(vm, running)
                        LightsOffButton(vm)
                        MorseSpeed(vm)
                    }
                }
            }
            val main: @Composable ColumnScope.(landscape: Boolean) -> Unit = { landscape ->
                when (tab) {
                    TAB_EFFECTS -> EffectsTab(vm, cfg.rows, cfg.cols, preview, running, hasLights, multicolor, cfg.customEffects, onEditCustom, first = landscape)
                    TAB_PADS -> PadsTab(vm, cfg.rows, cfg.cols, cfg.slots, preview, multicolor, landscape)
                    TAB_MUSIC -> MusicTab(vm, running, multicolor, first = landscape)
                    else -> MorseTab(vm, running, first = landscape)
                }
            }
            val stop: @Composable () -> Unit = {
                Button(
                    // Stays on the current tab. On Pads the pads stay ready after the reset.
                    onClick = { if (tab == TAB_PADS) vm.c.resetPads() else vm.stopEffect() },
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
                    onClick = { if (tab == TAB_PADS) vm.c.resetPads() else vm.stopEffect() },
                    modifier = Modifier.width(88.dp).height(88.dp),
                    shape = MaterialTheme.shapes.large,
                    contentPadding = PaddingValues(Space.S),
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
            val listScroll = tabScrolls.getOrPut(tab) { ScrollState(0) }
            val sideScroll = sideScrolls.getOrPut(tab) { ScrollState(0) }
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).padding(horizontal = Space.Screen)) {
                if (twoPane) {
                    // Landscape: preview, the tab's settings and Stop on the left, the rest on the right.
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(Space.XL)) {
                        Column(Modifier.weight(0.4f).fillMaxHeight()) {
                            VGap(Space.M)
                            // Stop sits next to the pinned preview: always on screen, never over the
                            // settings, whatever the screen height (S9 on its side).
                            Row(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                                Box(Modifier.weight(1f)) { previewCard() }
                                stopCompact()
                            }
                            VGap(Space.M)
                            Column(Modifier.weight(1f).verticalScroll(sideScroll)) {
                                side(true)
                                VGap(Space.M)
                            }
                        }
                        Column(Modifier.weight(0.6f).fillMaxHeight()) {
                            TabBody(tab, listScroll) { main(true) }
                        }
                    }
                } else Column(Modifier.fillMaxSize()) {
                    VGap(Space.M)
                    previewCard()
                    TabBody(tab, listScroll) {
                        side(false)
                        main(false)
                    }
                    VGap(Space.M)
                    stop()
                    VGap(Space.M)
                }
            }
        }
    }
}

/**
 * The part under the pinned preview: scrolls on every tab except Pads (the pads take all the
 * room that is left). Every tab has its own scroll position (kept across rotation).
 */
@Composable
private fun ColumnScope.TabBody(tab: Int, scroll: ScrollState, content: @Composable ColumnScope.() -> Unit) {
    if (tab == TAB_PADS) {
        Column(Modifier.weight(1f)) {
            VGap(Space.M)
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
            Box(Modifier.fillMaxWidth().height(Space.M), contentAlignment = Alignment.BottomCenter) {
                HorizontalDivider(Modifier.alpha(edge), color = MaterialTheme.colorScheme.outlineVariant)
            }
            Column(Modifier.weight(1f).verticalScroll(scroll)) {
                content()
                VGap(Space.L)
            }
        }
    }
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
private fun SheetHandle() {
    Box(
        Modifier.fillMaxWidth().padding(top = Space.S, bottom = Space.XS),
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
